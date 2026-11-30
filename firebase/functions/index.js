'use strict';
const {initializeApp} = require('firebase-admin/app');
const {getAuth} = require('firebase-admin/auth');
const {getFirestore, FieldValue} = require('firebase-admin/firestore');
const {onCall, HttpsError} = require('firebase-functions/v2/https');
const {onSchedule} = require('firebase-functions/v2/scheduler');
const {createHash} = require('node:crypto');
const P = require('./policy');
initializeApp();
const db = getFirestore();
const authAdmin = getAuth();
const INITIAL_ADMIN_UID = 'LEwIwniRIhcl8XzzvZnkwn55uVu1';
const DEFAULTS = {maxLoans: 3, loanDays: 14, renewalDays: 7, maxRenewals: 1, dailyFine: 3000};
const id = value => { P.ensure(typeof value === 'string' && /^[a-zA-Z0-9_-]{1,128}$/.test(value), 'Mã định danh không hợp lệ.'); return value; };
const key = (uid, bookId) => createHash('sha256').update(uid + ':' + bookId).digest('hex');
const policyRef = db.doc('settings/library');

exports.bootstrapInitialAdmin = onCall({region:'asia-southeast1',maxInstances:1},async request=>{
  if (!request.auth || request.auth.uid !== INITIAL_ADMIN_UID) {
    throw new HttpsError('permission-denied','Tài khoản này không được phép khởi tạo admin.');
  }
  try {
    const user = await authAdmin.getUser(INITIAL_ADMIN_UID);
    await authAdmin.setCustomUserClaims(INITIAL_ADMIN_UID,{...user.customClaims,role:'admin'});
    await authAdmin.revokeRefreshTokens(INITIAL_ADMIN_UID);
    await db.collection('audit').add({actorId:INITIAL_ADMIN_UID,action:'bootstrapInitialAdmin',at:FieldValue.serverTimestamp()});
    return {success:true};
  } catch (error) {
    throw new HttpsError('internal','Không thể cấp quyền admin ban đầu.');
  }
});

function requireAdmin(request) {
  if (!request.auth || request.auth.token.role !== 'admin') {
    throw new HttpsError('permission-denied', 'Chỉ quản trị viên mới được thực hiện thao tác này.');
  }
  return request.auth.uid;
}

exports.adminUsers = onCall({region:'asia-southeast1',maxInstances:5},async request=>{
  const actorId = requireAdmin(request);
  const data = request.data || {};
  try {
    if (data.action === 'list') {
      const pageToken = typeof data.pageToken === 'string' ? data.pageToken : undefined;
      const result = await authAdmin.listUsers(1000, pageToken);
      return {
        users: result.users.map(user => ({
          uid: user.uid,
          email: user.email || '',
          displayName: user.displayName || '',
          phoneNumber: user.phoneNumber || '',
          disabled: user.disabled,
          emailVerified: user.emailVerified,
          role: user.customClaims?.role || 'reader',
          creationTime: user.metadata.creationTime,
          lastSignInTime: user.metadata.lastSignInTime || ''
        })),
        nextPageToken: result.pageToken || null
      };
    }
    if (data.action === 'setRole') {
      const uid = id(data.uid);
      const role = data.role;
      P.ensure(['reader','librarian','admin'].includes(role), 'Vai trò không hợp lệ.');
      P.ensure(uid !== actorId || role === 'admin', 'Không thể tự hạ quyền admin.');
      const target = await authAdmin.getUser(uid);
      await authAdmin.setCustomUserClaims(uid, {...target.customClaims, role});
      await authAdmin.revokeRefreshTokens(uid);
      await db.collection('audit').add({actorId,action:'setRole',targetId:uid,role,at:FieldValue.serverTimestamp()});
      return {success:true};
    }
    if (data.action === 'setDisabled') {
      const uid = id(data.uid);
      P.ensure(uid !== actorId, 'Không thể khóa tài khoản đang đăng nhập.');
      const disabled = data.disabled === true;
      await authAdmin.updateUser(uid, {disabled});
      await db.collection('audit').add({actorId,action:disabled?'disableUser':'enableUser',targetId:uid,at:FieldValue.serverTimestamp()});
      return {success:true};
    }
    throw new HttpsError('invalid-argument','Thao tác quản lý tài khoản không hợp lệ.');
  } catch (error) {
    if (error instanceof HttpsError) throw error;
    if (error instanceof P.PolicyError) throw new HttpsError('failed-precondition',error.message);
    throw new HttpsError('internal','Không thể quản lý tài khoản lúc này.');
  }
});

async function mutate(user, data) {
  const command = data.command;
  P.ensure(['reserve','checkout','renew','return','cancel','expire','addBook'].includes(command), 'Thao tác không hợp lệ.');
  if (command === 'addBook') {
    P.staff(user);
    const requestId = id(data.requestId);
    const title = typeof data.title === 'string' ? data.title.trim() : '';
    const author = typeof data.author === 'string' ? data.author.trim() : '';
    P.ensure(title.length > 0 && title.length <= 200 && author.length > 0 && author.length <= 200, 'Tên sách và tác giả phải hợp lệ.');
    const copies = P.integer(data.copies, 1, 999, 'Số bản');
    const text = value => typeof value === 'string' ? value.trim().slice(0, 300) : '';
    const isbn = text(data.isbn), category = text(data.category), shelf = text(data.shelf);
    const description = typeof data.description === 'string' ? data.description.trim().slice(0, 4000) : '';
    const coverUrl = typeof data.coverUrl === 'string' ? data.coverUrl.trim() : '';
    P.ensure(coverUrl.length <= 2048, 'Đường dẫn ảnh bìa quá dài.');
    if (coverUrl) {
      let parsedCover;
      try { parsedCover = new URL(coverUrl); }
      catch (_) { throw new P.PolicyError('Đường dẫn ảnh bìa không hợp lệ.'); }
      P.ensure(parsedCover.protocol === 'https:' && parsedCover.hostname && !parsedCover.username && !parsedCover.password,
          'Ảnh bìa phải dùng đường dẫn HTTPS hợp lệ.');
    }
    const pageCount = P.integer(data.pageCount === undefined ? 0 : data.pageCount, 0, 100000, 'Số trang');
    const receipt = db.doc(`receipts/${key(user.uid, requestId)}`);
    const bookRef = db.collection('books').doc();
    return db.runTransaction(async tx => {
      const cached = await tx.get(receipt);
      if (cached.exists) { P.ensure(cached.data().command === command, 'Mã yêu cầu đã được dùng cho thao tác khác.'); return cached.data().result; }
      const result = {bookId: bookRef.id};
      tx.create(bookRef, {title, author, copies, available: copies, archived: false, shelf, category, isbn, coverUrl, pageCount, description, createdAt: FieldValue.serverTimestamp()});
      tx.create(receipt, {command, result, createdAt: FieldValue.serverTimestamp()});
      tx.create(db.collection('audit').doc(), {actorId: user.uid, command, bookId: bookRef.id, at: FieldValue.serverTimestamp()});
      return result;
    });
  }
  const requestId = id(data.requestId);
  const receipt = db.doc(`receipts/${key(user.uid, requestId)}`);
  const loanRef = command === 'reserve' ? db.collection('loans').doc() : db.doc(`loans/${id(data.loanId)}`);
  return db.runTransaction(async tx => {
    const cached = await tx.get(receipt);
    if (cached.exists) { P.ensure(cached.data().command === command, 'Mã yêu cầu đã được dùng cho thao tác khác.'); return cached.data().result; }
    const today = P.day();
    const policySnap = await tx.get(policyRef);
    const policy = P.rules(policySnap.exists ? policySnap.data() : DEFAULTS);
    let before, next, bookId, readerId;
    if (command === 'reserve') { bookId = id(data.bookId); readerId = user.uid; }
    else {
      const snap = await tx.get(loanRef);P.ensure(snap.exists, 'Không tìm thấy phiếu.');
      before = snap.data();bookId = before.bookId;readerId = before.readerId;
      next = P.transition(command, user, before, today, policy);
    }
    const bookRef = db.doc(`books/${bookId}`), readerRef = db.doc(`readers/${readerId}`), activeRef = db.doc(`activeRequests/${key(readerId, bookId)}`);
    const [bookSnap, readerSnap, activeSnap] = await Promise.all([tx.get(bookRef), tx.get(readerRef), tx.get(activeRef)]);
    P.ensure(bookSnap.exists, 'Không tìm thấy sách.');
    const book = bookSnap.data(), active = readerSnap.exists ? readerSnap.data().activeCount : 0;
    P.integer(active,0,10000,'Số phiếu');P.integer(book.copies,1,999,'Số bản');P.integer(book.available,0,book.copies,'Tồn kho');
    let delta = 0;
    if (command === 'reserve') {
      const borrowed = await tx.get(db.collection('loans').where('readerId','==',readerId).where('status','==','BORROWED'));
      P.reserve(user,book,active,borrowed.docs.some(d=>d.data().dueDay<today),data.pickupDay,today,policy);
      P.ensure(!activeSnap.exists, 'Bạn đã có phiếu đang xử lý cho sách này.');
      next = {readerId,bookId,title:book.title,status:'RESERVED',pickupDay:data.pickupDay,dueDay:0,renewals:0,finePerDay:0,fine:0,createdAt:FieldValue.serverTimestamp()};
      delta=1;
    } else {
      P.ensure(activeSnap.exists && activeSnap.data().loanId === loanRef.id, 'Dữ liệu phiếu không nhất quán.');
      if (['cancel','return','expire'].includes(command))delta=-1;
    }
    P.ensure(active+delta>=0 && book.available-delta>=0 && book.available-delta<=book.copies,'Dữ liệu tồn kho không nhất quán.');
    tx.set(loanRef,{...next,updatedAt:FieldValue.serverTimestamp()});
    if(delta!==0){
      tx.set(readerRef,{activeCount:active+delta},{merge:true});tx.update(bookRef,{available:book.available-delta});
      if(delta===1)tx.create(activeRef,{loanId:loanRef.id});else tx.delete(activeRef);
    }
    const result={loanId:loanRef.id,status:next.status};
    tx.create(receipt,{command,result,createdAt:FieldValue.serverTimestamp()});
    tx.create(db.collection('audit').doc(),{actorId:user.uid,command,loanId:loanRef.id,at:FieldValue.serverTimestamp()});
    return result;
  });
}
exports.bookhub = onCall({region:'asia-southeast1',enforceAppCheck:true,maxInstances:10},async request=>{
  try {const user=P.actor(request.auth);P.ensure(request.data && typeof request.data==='object','Thiếu nội dung yêu cầu.');return await mutate(user,request.data);}
  catch(error){if(error instanceof P.PolicyError)throw new HttpsError('failed-precondition',error.message);throw new HttpsError('internal','Không thể xử lý. Thử lại với cùng mã yêu cầu.');}
});
exports.expireReservations = onSchedule({schedule:'every 30 minutes',timeZone:'Asia/Ho_Chi_Minh',region:'asia-southeast1',maxInstances:1},async()=>{
  const overdue=await db.collection('loans').where('status','==','RESERVED').where('pickupDay','<',P.day()).limit(200).get();
  for(const doc of overdue.docs){
    try{await mutate({uid:'scheduler',role:'system'},{command:'expire',loanId:doc.id,requestId:`expire_${doc.id}`});}
    catch(error){if(!(error instanceof P.PolicyError))throw error;}
  }
});
