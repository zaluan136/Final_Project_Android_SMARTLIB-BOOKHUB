'use strict';
const http = require('node:http');
const {initializeApp, applicationDefault} = require('firebase-admin/app');
const {getAuth} = require('firebase-admin/auth');
const {getFirestore, FieldValue} = require('firebase-admin/firestore');

const projectId = process.env.GOOGLE_CLOUD_PROJECT;
if (!projectId) throw new Error('Set GOOGLE_CLOUD_PROJECT before starting the local admin API.');
initializeApp({credential:applicationDefault(),projectId});
const auth = getAuth();
const db = getFirestore();
const port = Number(process.env.LOCAL_ADMIN_PORT || 4174);
const allowedOrigins = new Set(['http://localhost:5173', 'http://127.0.0.1:5173']);

function send(response,status,body){const headers={'Content-Type':'application/json; charset=utf-8','Access-Control-Allow-Headers':'Authorization, Content-Type','Access-Control-Allow-Methods':'GET, POST, OPTIONS','Vary':'Origin'};if(response.allowedOrigin)headers['Access-Control-Allow-Origin']=response.allowedOrigin;response.writeHead(status,headers);response.end(JSON.stringify(body));}
async function handler(request,response){
  const origin = request.headers.origin;
  if(origin && !allowedOrigins.has(origin)){send(response,403,{error:'Origin not allowed'});return;}
  response.allowedOrigin = origin;
  if(request.method==='OPTIONS'){send(response,204,{});return;}
  const bearer=(request.headers.authorization||'').match(/^Bearer (.+)$/);
  if(!bearer){send(response,401,{error:'Sign in required'});return;}
  let actor;
  try{actor=await auth.verifyIdToken(bearer[1]);}catch{send(response,401,{error:'Firebase ID token is invalid or expired'});return;}
  if(actor.role!=='admin'){send(response,403,{error:'Admin role required'});return;}
  if(request.method==='GET'&&request.url==='/admin/books'){
    const snap=await db.collection('books').limit(500).get();send(response,200,{books:snap.docs.map(doc=>({id:doc.id,...doc.data()}))});return;
  }
  if(request.method==='POST'&&request.url==='/admin/books'){
    let raw='';for await(const chunk of request)raw+=chunk;
    try{const data=JSON.parse(raw);const title=String(data.title||'').trim(),author=String(data.author||'').trim();const copies=Number(data.copies);if(!title||!author||!Number.isInteger(copies)||copies<1)throw new Error('Tiêu đề, tác giả và số bản hợp lệ là bắt buộc.');
      const book={title,author,isbn:String(data.isbn||''),category:String(data.category||''),shelf:String(data.shelf||''),coverUrl:String(data.coverUrl||''),pageCount:Number(data.pageCount)||0,description:String(data.description||''),copies,available:Number.isInteger(data.available)?data.available:copies,archived:data.archived===true};
      if(book.available<0||book.available>copies)throw new Error('Số bản có sẵn không hợp lệ.');
      if(data.id)await db.collection('books').doc(String(data.id)).set(book,{merge:true});else await db.collection('books').add(book);
      send(response,200,{success:true});
    }catch(error){send(response,400,{error:error.message});}return;
  }
  if(request.method==='GET'&&request.url==='/admin/loans'){
    const [loansSnap,readersSnap]=await Promise.all([db.collection('loans').limit(500).get(),db.collection('readers').limit(500).get()]);
    const readers=new Map(readersSnap.docs.map(doc=>[doc.id,doc.data()]));
    const loans=loansSnap.docs.map(doc=>{const loan=doc.data(),reader=readers.get(loan.readerId)||{};return{id:doc.id,...loan,readerEmail:reader.email||'',readerName:reader.displayName||reader.name||reader.email||loan.readerId};});
    loans.sort((a,b)=>(b.createdAt?.toMillis?.()||0)-(a.createdAt?.toMillis?.()||0));send(response,200,{loans});return;
  }
  if(request.method==='GET'&&request.url.startsWith('/admin/users')){
    try{
      const url=new URL(request.url,'http://localhost');
      const pageToken=url.searchParams.get('pageToken')||undefined;
      const page=await auth.listUsers(1000,pageToken);
      send(response,200,{users:page.users.map(user=>({uid:user.uid,email:user.email||'',displayName:user.displayName||'',phoneNumber:user.phoneNumber||'',disabled:user.disabled,emailVerified:user.emailVerified,role:user.customClaims?.role||'reader',creationTime:user.metadata.creationTime,lastSignInTime:user.metadata.lastSignInTime||''})),nextPageToken:page.pageToken||null});
    }catch(error){send(response,500,{error:error.message});}return;
  }
  if(request.method==='POST'&&request.url==='/admin/loans/return'){
    let raw='';for await(const chunk of request)raw+=chunk;
    try{
      const {loanId}=JSON.parse(raw);if(typeof loanId!=='string'||!loanId)throw new Error('Mã phiếu không hợp lệ.');
      const policyModule=require('./policy');const today=policyModule.day();const loanRef=db.collection('loans').doc(loanId);const policySnap=await db.doc('settings/library').get();const settings=policyModule.rules(policySnap.exists?policySnap.data():{maxLoans:3,loanDays:14,renewalDays:7,maxRenewals:1,dailyFine:3000});
      await db.runTransaction(async tx=>{const loanSnap=await tx.get(loanRef);if(!loanSnap.exists)throw new Error('Không tìm thấy phiếu.');const loan=loanSnap.data();const next=policyModule.transition('return',{uid:actor.uid,role:'admin'},loan,today,settings);const bookRef=db.collection('books').doc(loan.bookId);const bookSnap=await tx.get(bookRef);if(!bookSnap.exists)throw new Error('Không tìm thấy sách của phiếu.');const book=bookSnap.data();if(book.available>=book.copies)throw new Error('Số bản tồn kho đã tối đa.');tx.update(loanRef,{...next,updatedAt:FieldValue.serverTimestamp()});tx.update(bookRef,{available:book.available+1});const readerRef=db.collection('readers').doc(loan.readerId);tx.set(readerRef,{activeCount:FieldValue.increment(-1)},{merge:true});tx.delete(db.collection('activeRequests').doc(require('node:crypto').createHash('sha256').update(loan.readerId+':'+loan.bookId).digest('hex')));});
      await db.collection('audit').add({actorId:actor.uid,action:'returnLoan',loanId,at:FieldValue.serverTimestamp()});send(response,200,{success:true});
    }catch(error){send(response,400,{error:error.message});}return;
  }
  if(request.method==='POST'&&request.url==='/admin/users/role'){
    let raw='';for await(const chunk of request)raw+=chunk;
    try{
      const data=JSON.parse(raw);if(typeof data.uid!=='string'||!['reader','librarian','admin'].includes(data.role))throw new Error('Invalid UID or role');
      if(data.uid===actor.uid&&data.role!=='admin')throw new Error('Cannot remove your own admin role');
      const target=await auth.getUser(data.uid);await auth.setCustomUserClaims(data.uid,{...target.customClaims,role:data.role});await auth.revokeRefreshTokens(data.uid);
      await db.collection('audit').add({actorId:actor.uid,action:'setRole',targetId:data.uid,role:data.role,at:FieldValue.serverTimestamp()});send(response,200,{success:true});
    }catch(error){send(response,400,{error:error.message});}return;
  }
  if(request.method==='POST'&&request.url==='/admin/users/disabled'){
    let raw='';for await(const chunk of request)raw+=chunk;
    try{
      const data=JSON.parse(raw);if(typeof data.uid!=='string'||typeof data.disabled!=='boolean')throw new Error('Invalid UID or disabled state');
      if(data.uid===actor.uid)throw new Error('Cannot disable your own account');
      await auth.updateUser(data.uid,{disabled:data.disabled});await auth.revokeRefreshTokens(data.uid);
      await db.collection('audit').add({actorId:actor.uid,action:data.disabled?'disableUser':'enableUser',targetId:data.uid,at:FieldValue.serverTimestamp()});send(response,200,{success:true});
    }catch(error){send(response,400,{error:error.message});}return;
  }
  send(response,404,{error:'Route not found'});
}
http.createServer((request,response)=>{handler(request,response).catch(error=>send(response,500,{error:error.message}));}).listen(port,'127.0.0.1',()=>console.log(`Local Firebase admin API listening at http://127.0.0.1:${port}`));
