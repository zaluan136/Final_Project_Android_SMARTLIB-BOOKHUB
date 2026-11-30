'use strict';
const http = require('node:http');
const {getAuth} = require('firebase-admin/auth');
const functions = require('./index');

const port = Number(process.env.LOCAL_ADMIN_PORT || 4174);
const origins = new Set(['http://localhost:5173', 'http://127.0.0.1:5173']);
const methods = new Set(['adminLibrary', 'adminUsers', 'bookhub', 'bootstrapInitialAdmin']);

function send(res, status, body, origin) {
  const headers = {'Content-Type':'application/json; charset=utf-8', 'Cache-Control':'no-store',
    'Access-Control-Allow-Headers':'Authorization, Content-Type',
    'Access-Control-Allow-Methods':'POST, OPTIONS', 'Vary':'Origin'};
  if (origin && origins.has(origin)) headers['Access-Control-Allow-Origin'] = origin;
  res.writeHead(status, headers);
  res.end(JSON.stringify(body));
}

async function handle(req, res) {
  const origin = req.headers.origin;
  if (origin && !origins.has(origin)) return send(res, 403, {error:'Origin not allowed'});
  if (req.method === 'OPTIONS') return send(res, 204, {}, origin);
  const name = (req.url || '').slice(1);
  if (req.method !== 'POST' || !methods.has(name)) return send(res, 404, {error:'Not found'}, origin);
  const match = (req.headers.authorization || '').match(/^Bearer (.+)$/);
  if (!match) return send(res, 401, {error:'Cần đăng nhập.'}, origin);
  let token;
  try { token = await getAuth().verifyIdToken(match[1], true); }
  catch (_) { return send(res, 401, {error:'Phiên đăng nhập không hợp lệ.'}, origin); }
  try {
    let raw = '';
    for await (const chunk of req) {
      raw += chunk;
      if (raw.length > 65536) return send(res, 413, {error:'Dữ liệu quá lớn.'}, origin);
    }
    const data = JSON.parse(raw || '{}');
    const result = await functions[name].run({auth:{uid:token.uid,token},data});
    return send(res, 200, {result}, origin);
  } catch (error) {
    const expected = ['failed-precondition','invalid-argument','permission-denied','unauthenticated'].includes(error.code);
    return send(res, expected ? 400 : 500,
        {error:expected ? error.message : 'Không thể xử lý. Kiểm tra backend và Firebase.',code:error.code || 'internal'}, origin);
  }
}

http.createServer((req,res)=>handle(req,res).catch(()=>send(res,500,{error:'Lỗi máy chủ.'})))
    .listen(port,'127.0.0.1',()=>console.log(`SmartLib local API: http://127.0.0.1:${port}`));
