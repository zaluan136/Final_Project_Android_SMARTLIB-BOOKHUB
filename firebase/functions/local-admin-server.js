"use strict";
const http = require("node:http");
const { getAuth } = require("firebase-admin/auth");
const functions = require("./index");
const { searchHardcover } = require("./hardcover");

const port = Number(process.env.LOCAL_ADMIN_PORT || 4174);
const origins = new Set(["http://localhost:5173", "http://127.0.0.1:5173"]);
const methods = new Set([
  "adminLibrary",
  "adminUsers",
  "bookhub",
  "bootstrapInitialAdmin",
  "hardcoverSearch",
]);

function send(res, status, body, origin) {
  const headers = {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "Access-Control-Allow-Headers": "Authorization, Content-Type",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    Vary: "Origin",
  };
  if (origin && origins.has(origin))
    headers["Access-Control-Allow-Origin"] = origin;
  res.writeHead(status, headers);
  res.end(JSON.stringify(body));
}

async function handle(req, res) {
  const origin = req.headers.origin;
  if (origin && !origins.has(origin))
    return send(res, 403, { error: "Origin not allowed" });
  if (req.method === "OPTIONS") return send(res, 204, {}, origin);
  const name = (req.url || "").slice(1);
  if (req.method !== "POST" || !methods.has(name))
    return send(res, 404, { error: "Not found" }, origin);
  const match = (req.headers.authorization || "").match(/^Bearer (.+)$/);
  if (!match) return send(res, 401, { error: "Cần đăng nhập." }, origin);
  let token;
  try {
    token = await getAuth().verifyIdToken(match[1], true);
  } catch (_) {
    return send(res, 401, { error: "Phiên đăng nhập không hợp lệ." }, origin);
  }
  try {
    let raw = "";
    for await (const chunk of req) {
      raw += chunk;
      if (raw.length > 65536)
        return send(res, 413, { error: "Dữ liệu quá lớn." }, origin);
    }
    const data = JSON.parse(raw || "{}");
    if (name === "hardcoverSearch") {
      if (
        token.email_verified !== true ||
        !["admin", "librarian"].includes(token.role)
      ) {
        return send(
          res,
          403,
          { error: "Cần tài khoản nhân viên đã xác minh email." },
          origin,
        );
      }
      try {
        const result = await searchHardcover(
          data.query,
          process.env.HARDCOVER_API_TOKEN,
        );
        return send(res, 200, { result }, origin);
      } catch (error) {
        const message = !process.env.HARDCOVER_API_TOKEN?.trim()
          ? "Backend chưa nhận HARDCOVER_API_TOKEN. Hãy khởi động lại backend sau khi cấu hình."
          : /HTTP (401|403)/.test(error.message)
            ? "Token Hardcover không hợp lệ hoặc đã hết hạn."
            : /HTTP 429/.test(error.message)
              ? "Hardcover đang giới hạn yêu cầu. Vui lòng thử lại sau."
              : "Không lấy được dữ liệu Hardcover. Kiểm tra kết nối và thử lại.";
        return send(res, 503, { error: message }, origin);
      }
    }
    const result = await functions[name].run({
      auth: { uid: token.uid, token },
      data,
    });
    return send(res, 200, { result }, origin);
  } catch (error) {
    const expected = [
      "failed-precondition",
      "invalid-argument",
      "permission-denied",
      "unauthenticated",
    ].includes(error.code);
    return send(
      res,
      expected ? 400 : 500,
      {
        error: expected
          ? error.message
          : "Không thể xử lý. Kiểm tra backend và Firebase.",
        code: error.code || "internal",
      },
      origin,
    );
  }
}

let expiryRunning = false;
async function expireLocalReservations() {
  if (expiryRunning) return;
  expiryRunning = true;
  try {
    await functions.expireReservations.run({});
  } catch (error) {
    console.error("Không thể xử lý phiếu hết hạn:", error.message);
  } finally {
    expiryRunning = false;
  }
}

http
  .createServer((req, res) =>
    handle(req, res).catch(() => send(res, 500, { error: "Lỗi máy chủ." })),
  )
  .listen(port, "127.0.0.1", () => {
    console.log(`SmartLib local API: http://127.0.0.1:${port}`);
    expireLocalReservations();
    setInterval(expireLocalReservations, 30 * 60 * 1000);
  });
