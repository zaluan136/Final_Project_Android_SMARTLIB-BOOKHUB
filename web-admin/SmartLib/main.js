import { analyticsReady, auth, db, secondaryAuth } from "./firebase.js";
import {
  createUserWithEmailAndPassword,
  onAuthStateChanged,
  sendEmailVerification,
  signInWithEmailAndPassword,
  signOut,
} from "firebase/auth";
import {
  collection,
  doc,
  getDocFromServer,
  getDocsFromServer,
  limit,
  query as firestoreQuery,
} from "firebase/firestore";

void analyticsReady;
const initialAdminUid = "edm47evBHnWIO4BgcU5sjrNL0323";
const localCall =
  (name) =>
  async (data = {}) => {
    const token = await auth.currentUser.getIdToken();
    let response;
    try {
      response = await fetch("http://127.0.0.1:4174/" + name, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: "Bearer " + token,
        },
        body: JSON.stringify(data),
      });
    } catch (_) {
      throw new Error(
        "Không kết nối được backend local. Hãy chạy backend ở cổng 4174.",
      );
    }
    const payload = await response.json();
    if (!response.ok) throw new Error(payload.error || "Lỗi backend.");
    return { data: payload.result };
  };
const bootstrapInitialAdmin = localCall("bootstrapInitialAdmin");
const adminUsersCall = localCall("adminUsers");
const adminLibraryCall = localCall("adminLibrary");
const bookhubCall = localCall("bookhub");
const hardcoverSearch = localCall("hardcoverSearch");
const $ = (id) => document.getElementById(id);
const escapeHtml = (value) =>
  String(value ?? "").replace(
    /[&<>"']/g,
    (char) =>
      ({
        "&": "&amp;",
        "<": "&lt;",
        ">": "&gt;",
        '"': "&quot;",
        "'": "&#39;",
      })[char],
  );
let allUsers = [];
let allBooks = [];
let currentUser = null;
let currentRole = "";
let query = "";

const roleLabel = (role) =>
  ({ admin: "Quản trị viên", librarian: "Thủ thư", reader: "Độc giả" })[role] ||
  role;
const notify = (message) => {
  $("toast").textContent = message;
  $("toast").style.display = "block";
  clearTimeout(window.toastTimer);
  window.toastTimer = setTimeout(() => {
    $("toast").style.display = "none";
  }, 2800);
};
async function localAdminRequest(path, options = {}) {
  const method = options.method || "GET";
  const body = options.body ? JSON.parse(options.body) : {};
  let response;
  if (path === "/admin/books" && method === "GET") {
    const snapshot = await getDocsFromServer(
      firestoreQuery(collection(db, "books"), limit(500)),
    );
    return {
      books: snapshot.docs.map((item) => ({ ...item.data(), id: item.id })),
    };
  } else if (path === "/admin/books" && method === "POST") {
    response = await adminLibraryCall({
      action: "saveBook",
      id: body.id,
      book: body,
      requestId: body.requestId || crypto.randomUUID(),
    });
  } else if (path === "/admin/books/archive" && method === "POST") {
    response = await adminLibraryCall({
      action: "archiveBook",
      id: body.id,
      archived: body.archived,
    });
  } else if (path === "/admin/loans" && method === "GET") {
    const [loanSnapshot, readerSnapshot] = await Promise.all([
      getDocsFromServer(firestoreQuery(collection(db, "loans"), limit(500))),
      getDocsFromServer(firestoreQuery(collection(db, "readers"), limit(500))),
    ]);
    const readers = new Map(
      readerSnapshot.docs.map((item) => [item.id, item.data()]),
    );
    const loans = loanSnapshot.docs
      .map((item) => {
        const loan = item.data(),
          reader = readers.get(loan.readerId) || {};
        return {
          ...loan,
          id: item.id,
          readerEmail: reader.email || "",
          readerName: reader.displayName || reader.name || reader.email || "",
          createdAtMillis: loan.createdAt?.toMillis?.() || 0,
        };
      })
      .sort((a, b) => b.createdAtMillis - a.createdAtMillis);
    return { loans };
  } else if (path === "/admin/loans/return" && method === "POST") {
    response = await adminLibraryCall({
      action: "returnLoan",
      loanId: body.loanId,
      requestId: crypto.randomUUID(),
    });
  } else if (path === "/admin/loans/checkout" && method === "POST") {
    response = await adminLibraryCall({
      action: "checkoutLoan",
      loanId: body.loanId,
      requestId: crypto.randomUUID(),
    });
  } else if (path === "/admin/settings" && method === "GET") {
    const snapshot = await getDocFromServer(doc(db, "settings", "library"));
    return {
      settings: snapshot.exists()
        ? snapshot.data()
        : {
            maxLoans: 3,
            loanDays: 14,
            renewalDays: 7,
            maxRenewals: 1,
            dailyFine: 3000,
          },
    };
  } else if (path === "/admin/settings" && method === "POST") {
    response = await adminLibraryCall({
      action: "saveSettings",
      settings: body,
    });
  } else if (path.startsWith("/admin/users") && method === "GET") {
    const pageToken = new URLSearchParams(path.split("?")[1] || "").get(
      "pageToken",
    );
    response = await adminUsersCall({
      action: "list",
      pageToken: pageToken || undefined,
    });
  } else if (path === "/admin/users/role" && method === "POST") {
    response = await adminUsersCall({
      action: "setRole",
      uid: body.uid,
      role: body.role,
    });
  } else if (path === "/admin/users/disabled" && method === "POST") {
    response = await adminUsersCall({
      action: "setDisabled",
      uid: body.uid,
      disabled: body.disabled,
    });
  } else {
    throw new Error("Thao tác quản trị không được hỗ trợ.");
  }
  return response.data;
}
const callableError = (error) =>
  error.message || "Có lỗi xảy ra. Vui lòng thử lại.";

let currentPage = "overview";
function setupNav() {
  const items = [
    ["overview", "⌂", "Tổng quan"],
    ["books", "▤", "Quản lý sách"],
    ["loans", "⇄", "Mượn và trả"],
  ];
  if (currentRole === "admin")
    items.push(["users", "♙", "Tài khoản"], ["settings", "⚙", "Quy định"]);
  $("nav").innerHTML = items
    .map(
      (item) =>
        '<button class="' +
        (currentPage === item[0] ? "active" : "") +
        '" data-page="' +
        item[0] +
        '" title="' +
        item[2] +
        '" aria-label="' +
        item[2] +
        '"><i>' +
        item[1] +
        "</i><span>" +
        item[2] +
        "</span></button>",
    )
    .join("");
  $("nav")
    .querySelectorAll("[data-page]")
    .forEach(
      (button) => (button.onclick = () => openPage(button.dataset.page)),
    );
}
async function openPage(page) {
  if (["users", "settings"].includes(page) && currentRole !== "admin")
    page = "books";
  currentPage = page;
  setupNav();
  $("search").hidden = page !== "users";
  $("title").textContent = {
    overview: "Tổng quan",
    books: "Quản lý sách",
    loans: "Mượn và trả",
    users: "Quản lý tài khoản",
    settings: "Quy định thư viện",
  }[page];
  if (page === "users") return loadUsers();
  if (page === "settings") return loadSettings();
  if (page === "books" || page === "loans") {
    $("content").innerHTML =
      '<section class="card loading">Đang tải dữ liệu thư viện…</section>';
    try {
      const path = page === "books" ? "/admin/books" : "/admin/loans";
      const result = await localAdminRequest(path);
      const items = page === "books" ? result.books : result.loans;
      const headers =
        page === "books"
          ? [
              "Tên sách",
              "Tác giả",
              "Thể loại",
              "Kệ",
              "Có sẵn / Tổng",
              "Trạng thái",
              "Thao tác",
            ]
          : [
              "Sách",
              "Người mượn",
              "Ngày tạo",
              "Ngày nhận",
              "Hạn trả",
              "Trạng thái",
            ];
      let rows;
      if (page === "books") {
        allBooks = items;
        rows = items
          .map(
            (x) =>
              '<article class="catalog-book"><div class="catalog-main"><span class="book-thumb" data-book-cover="' +
              escapeHtml(x.id) +
              '" aria-label="Chưa có ảnh bìa">▤</span><div class="catalog-info"><button class="book-title" onclick="showBookDetails(\'' +
              escapeHtml(x.id) +
              "')\">" +
              escapeHtml(x.title || "Không có tên") +
              "</button><p>" +
              escapeHtml(x.author || "Chưa có tác giả") +
              '</p><p class="catalog-meta">' +
              escapeHtml(x.category || "Chưa có thể loại") +
              " · Kệ: " +
              escapeHtml(x.shelf || "—") +
              '</p><div class="catalog-status"><span class="pill ' +
              (x.archived ? "warn" : "") +
              '">' +
              (x.archived ? "Đã lưu trữ" : "Đang sử dụng") +
              "</span><span>Có sẵn: " +
              escapeHtml(x.available) +
              " / " +
              escapeHtml(x.copies) +
              '</span></div></div></div><div class="catalog-actions"><button onclick="editBook(\'' +
              escapeHtml(x.id) +
              "')\">Sửa</button><button onclick=\"archiveBook('" +
              escapeHtml(x.id) +
              "'," +
              !x.archived +
              ')">' +
              (x.archived ? "Khôi phục" : "Lưu trữ") +
              "</button></div></article>",
          )
          .join("");
      } else {
        const today = Math.floor((Date.now() + 7 * 3600000) / 86400000);
        rows = items
          .map((x) => {
            const pickup = x.pickupDay
              ? new Date(
                  x.pickupDay * 86400000 - 7 * 3600000,
                ).toLocaleDateString("vi-VN")
              : "—";
            const due = x.dueDay
              ? new Date(x.dueDay * 86400000 - 7 * 3600000).toLocaleDateString(
                  "vi-VN",
                )
              : "—";
            const created = x.createdAtMillis
              ? new Date(x.createdAtMillis).toLocaleDateString("vi-VN")
              : "—";
            const late = x.status === "BORROWED" && x.dueDay < today;
            const action =
              x.status === "BORROWED"
                ? "<button onclick=\"returnLoan('" +
                  escapeHtml(x.id) +
                  "')\">Ghi nhận trả</button>"
                : x.status === "RESERVED"
                  ? "<button onclick=\"approveLoan('" +
                    escapeHtml(x.id) +
                    "')\">Duyệt phiếu</button>"
                  : x.status === "APPROVED" && x.pickupDay === today
                    ? "<button onclick=\"checkoutLoan('" +
                      escapeHtml(x.id) +
                      "')\">Bàn giao sách</button>"
                    : x.status === "APPROVED"
                      ? "Chờ ngày hẹn"
                      : "—";
            return (
              "<tr><td>" +
              escapeHtml(x.title || "—") +
              "</td><td>" +
              escapeHtml(x.readerName || x.readerId || "—") +
              '<small class="table-sub">' +
              escapeHtml(x.readerEmail || "") +
              "</small></td><td>" +
              created +
              "</td><td>" +
              pickup +
              "</td><td>" +
              due +
              '</td><td><span class="pill ' +
              (late ? "warn" : "") +
              '">' +
              (late ? "Quá hạn" : escapeHtml(x.status || "—")) +
              "</span></td><td>" +
              action +
              "</td></tr>"
            );
          })
          .join("");
      }
      const list =
        page === "books"
          ? '<div class="catalog-grid">' +
            (rows ||
              '<p class="empty">Chưa có sách. Chọn Thêm sách để bắt đầu.</p>') +
            "</div>"
          : '<div class="scroll"><table><thead><tr>' +
            headers.map((x) => "<th>" + x + "</th>").join("") +
            "<th>Thao tác</th></tr></thead><tbody>" +
            (rows ||
              '<tr><td colspan="7" class="empty">Chưa có dữ liệu</td></tr>') +
            "</tbody></table></div>";
      $("content").innerHTML =
        '<section class="card"><div class="toolbar"><h2>' +
        (page === "books" ? "Danh mục sách" : "Phiếu mượn và trả") +
        "</h2>" +
        (page === "books"
          ? '<button class="primary" onclick="addBook()">＋ Thêm sách</button>'
          : "") +
        '<button id="refreshData">↻ Làm mới</button></div>' +
        list +
        "</section>";
      if (page === "books") {
        $("content")
          .querySelectorAll("[data-book-cover]")
          .forEach((cover) => {
            const book = allBooks.find(
              (item) => item.id === cover.dataset.bookCover,
            );
            if (
              !book ||
              typeof book.coverUrl !== "string" ||
              !book.coverUrl.startsWith("https://")
            )
              return;
            const image = document.createElement("img");
            image.alt = "Bìa sách " + (book.title || "");
            image.referrerPolicy = "no-referrer";
            image.onload = () => {
              cover.replaceChildren(image);
              cover.removeAttribute("aria-label");
            };
            image.src = book.coverUrl;
          });
      }
      $("refreshData").onclick = () => openPage(page);
    } catch (error) {
      $("content").innerHTML =
        '<section class="card error-card"><h2>Không tải được dữ liệu</h2><p>' +
        escapeHtml(error.message) +
        "</p><button onclick=\"openPage('" +
        page +
        "')\">Thử lại</button></section>";
    }
    return;
  }
  try {
    const [bookResult, loanResult, users] = await Promise.all([
      localAdminRequest("/admin/books"),
      localAdminRequest("/admin/loans"),
      currentRole === "admin" ? fetchUsers() : Promise.resolve([]),
    ]);
    allUsers = users;
    const borrowed = loanResult.loans.filter(
      (x) => x.status === "BORROWED",
    ).length;
    const overdue = loanResult.loans.filter(
      (x) =>
        x.status === "BORROWED" &&
        x.dueDay < Math.floor((Date.now() + 7 * 3600000) / 86400000),
    ).length;
    const accountCard =
      currentRole === "admin"
        ? '<button class="card stat nav-stat" onclick="openPage(\'users\')"><span class="symbol">♙</span><strong>' +
          allUsers.length +
          "</strong>Tài khoản</button>"
        : "";
    const accountAction =
      currentRole === "admin"
        ? "<button onclick=\"openPage('users')\">Quản lý tài khoản và vai trò</button>"
        : "";
    $("content").innerHTML =
      '<section class="hero"><small>SMARTLIB · LIBRARY OPERATIONS</small><h2>Trung tâm quản lý thư viện</h2><p>Theo dõi sách, người mượn và hạn trả.</p></section><div class="stats"><button class="card stat nav-stat" onclick="openPage(\'books\')"><span class="symbol">▤</span><strong>' +
      bookResult.books.filter((x) => !x.archived).length +
      '</strong>Đầu sách (tối đa 500)</button><button class="card stat nav-stat" onclick="openPage(\'loans\')"><span class="symbol">⇄</span><strong>' +
      borrowed +
      '</strong>Đang mượn (tối đa 500 phiếu)</button><button class="card stat nav-stat" onclick="openPage(\'loans\')"><span class="symbol">◷</span><strong>' +
      overdue +
      "</strong>Quá hạn (tối đa 500 phiếu)</button>" +
      accountCard +
      '</div><section class="card"><h2>Chức năng thư viện</h2><div class="toolbar"><button onclick="openPage(\'books\')">Quản lý sách</button><button onclick="openPage(\'loans\')">Theo dõi mượn và trả</button>' +
      accountAction +
      "</div></section>";
  } catch (error) {
    $("content").innerHTML =
      '<section class="card error-card"><h2>Không tải được dữ liệu</h2><p>' +
      escapeHtml(error.message) +
      "</p></section>";
  }
}
async function loadSettings() {
  $("content").innerHTML =
    '<section class="card loading">Đang tải quy định thư viện…</section>';
  try {
    const result = await localAdminRequest("/admin/settings");
    const settings = result.settings;
    $("content").innerHTML = `<section class="card">
      <h2>Quy định mượn sách</h2>
      <p class="muted">Các thay đổi áp dụng cho những yêu cầu mới trên app và web.</p>
      <form id="settingsForm">
        <label>Số phiếu mượn tối đa<input name="maxLoans" type="number" min="1" max="20" required></label>
        <label>Số ngày mượn<input name="loanDays" type="number" min="1" max="90" required></label>
        <label>Số ngày gia hạn<input name="renewalDays" type="number" min="1" max="30" required></label>
        <label>Số lần gia hạn tối đa<input name="maxRenewals" type="number" min="0" max="5" required></label>
        <label>Phí quá hạn mỗi ngày (VND)<input name="dailyFine" type="number" min="0" max="100000" step="1000" required></label>
        <div class="actions"><button class="primary" type="submit">Lưu quy định</button></div>
      </form>
    </section>`;
    const form = $("settingsForm");
    for (const key of [
      "maxLoans",
      "loanDays",
      "renewalDays",
      "maxRenewals",
      "dailyFine",
    ]) {
      form.elements[key].value = settings[key];
    }
    form.onsubmit = async (event) => {
      event.preventDefault();
      const button = form.querySelector('[type="submit"]');
      button.disabled = true;
      const values = Object.fromEntries(new FormData(form));
      for (const key of Object.keys(values)) values[key] = Number(values[key]);
      try {
        await localAdminRequest("/admin/settings", {
          method: "POST",
          body: JSON.stringify(values),
        });
        notify("Đã lưu quy định thư viện.");
      } catch (error) {
        notify(callableError(error));
      } finally {
        button.disabled = false;
      }
    };
  } catch (error) {
    $("content").innerHTML =
      `<section class="card error-card"><h2>Không tải được quy định</h2><p>${escapeHtml(error.message)}</p><button onclick="loadSettings()">Thử lại</button></section>`;
  }
}
window.loadSettings = loadSettings;
window.openPage = openPage;
window.showBookDetails = (id) => {
  const book = allBooks.find((item) => item.id === id);
  if (!book) return;
  const dialog = document.createElement("dialog");
  dialog.innerHTML = `<div class="book-detail">
    <div class="book-cover-placeholder">Chưa có ảnh bìa</div>
    <div><h2></h2><p class="book-author"></p><p class="book-info"></p><p class="book-description"></p></div>
    </div><div class="actions"><button type="button" class="book-close">Đóng</button><button type="button" class="primary book-edit">Sửa sách</button></div>`;
  dialog.querySelector("h2").textContent = book.title || "Không có tên";
  dialog.querySelector(".book-author").textContent =
    book.author || "Chưa có tác giả";
  dialog.querySelector(".book-info").textContent = [
    "ISBN: " + (book.isbn || "Chưa có"),
    "Thể loại: " + (book.category || "Chưa có"),
    "Nhà xuất bản: " + (book.publisher || "Chưa có"),
    "Ngày xuất bản: " + (book.publishedDate || "Chưa có"),
    "Ngôn ngữ: " + (book.language || "Chưa có"),
    "Số trang: " + (book.pageCount || "Chưa có"),
    "Kệ: " + (book.shelf || "Chưa có"),
  ].join(" · ");
  dialog.querySelector(".book-description").textContent =
    book.description || "Chưa có mô tả.";
  if (
    typeof book.coverUrl === "string" &&
    book.coverUrl.startsWith("https://")
  ) {
    const image = document.createElement("img");
    image.className = "book-cover";
    image.alt = "Bìa sách " + (book.title || "");
    image.referrerPolicy = "no-referrer";
    image.onload = () =>
      dialog.querySelector(".book-cover-placeholder").replaceWith(image);
    image.onerror = () => {
      dialog.querySelector(".book-cover-placeholder").textContent =
        "Không tải được ảnh bìa";
    };
    image.src = book.coverUrl;
  }
  document.body.append(dialog);
  dialog.querySelector(".book-close").onclick = () => dialog.close();
  dialog.querySelector(".book-edit").onclick = () => {
    dialog.close();
    openBookDialog(book);
  };
  dialog.addEventListener("close", () => dialog.remove());
  dialog.showModal();
};
window.addBook = () => openBookDialog();
window.editBook = (id) => {
  const book = allBooks.find((item) => item.id === id);
  if (book) openBookDialog(book);
};
window.archiveBook = async (id, archived) => {
  const book = allBooks.find((item) => item.id === id);
  if (
    !book ||
    !confirm((archived ? "Lưu trữ" : "Khôi phục") + " sách " + book.title + "?")
  )
    return;
  try {
    await localAdminRequest("/admin/books/archive", {
      method: "POST",
      body: JSON.stringify({ id, archived }),
    });
    notify(archived ? "Đã lưu trữ sách." : "Đã khôi phục sách.");
    await openPage("books");
  } catch (error) {
    notify(callableError(error));
  }
};
function openBookDialog(book = null) {
  const requestId = crypto.randomUUID();
  const dialog = document.createElement("dialog");
  dialog.innerHTML = `<form id="bookForm"><h2>${book ? "Chỉnh sửa sách" : "Thêm sách"}</h2>
    <label>Tìm theo tên sách hoặc ISBN<input id="bookQuery" placeholder="Nhập tên sách hoặc ISBN"></label>
    <button type="button" id="bookSearch">Tìm thông tin sách</button>
    <p id="bookSearchStatus" role="status"></p><div id="bookResults"></div>
    <label>Tên sách<input name="title" required maxlength="200"></label>
    <label>Tác giả<input name="author" required maxlength="200"></label>
    <label>ISBN<input name="isbn"></label><label>Thể loại<input name="category"></label>
    <label>Ảnh bìa (URL)<input name="coverUrl" type="url"></label><label>Số trang<input name="pageCount" type="number" min="0" max="100000"></label>
    <label>Nhà xuất bản<input name="publisher" maxlength="300"></label><label>Ngày xuất bản<input name="publishedDate" maxlength="50"></label><label>Ngôn ngữ<input name="language" maxlength="50"></label><label>Tóm tắt<textarea name="description" maxlength="4000"></textarea></label>
    <label>Vị trí kệ<input name="shelf"></label><label>Số bản<input name="copies" type="number" min="1" max="999" value="1" required></label>
    <div class="actions"><button type="button" id="bookCancel">Hủy</button><button class="primary" type="submit">${book ? "Lưu thay đổi" : "Thêm sách"}</button></div></form>`;
  document.body.append(dialog);
  const form = dialog.querySelector("#bookForm");
  const status = dialog.querySelector("#bookSearchStatus");
  if (book) {
    for (const field of [
      "title",
      "author",
      "isbn",
      "category",
      "coverUrl",
      "pageCount",
      "description",
      "publisher",
      "publishedDate",
      "language",
      "shelf",
      "copies",
    ]) {
      form.elements[field].value = book[field] ?? "";
    }
    dialog.querySelector("#bookQuery").value = book.isbn || book.title || "";
  }
  const results = dialog.querySelector("#bookResults");
  dialog.querySelector("#bookCancel").onclick = () => dialog.close();
  dialog.addEventListener("close", () => dialog.remove());
  let searchVersion = 0;
  dialog.querySelector("#bookSearch").onclick = async () => {
    const term = dialog.querySelector("#bookQuery").value.trim();
    if (!term) {
      status.textContent = "Nhập tên sách hoặc ISBN.";
      return;
    }
    const version = ++searchVersion;
    const isbn = term.replace(/[\s-]/g, "");
    const query = /^(?:97[89]\d{10}|\d{9}[\dXx])$/.test(isbn)
      ? "isbn:" + isbn
      : term;
    status.textContent = "Đang tìm các ấn bản tiếng Việt và tiếng Anh…";
    results.replaceChildren();
    const fetchJson = async (url) => {
      const response = await fetch(url);
      if (!response.ok) throw new Error("HTTP " + response.status);
      return response.json();
    };
    const google =
      "https://www.googleapis.com/books/v1/volumes?q=" +
      encodeURIComponent(query) +
      "&maxResults=30&projection=full";
    const open =
      "https://openlibrary.org/search.json?q=" +
      encodeURIComponent(term) +
      "&lang=vi&limit=15&fields=key,title,author_name,subject,editions,editions.key,editions.title,editions.isbn,editions.publisher,editions.publish_date,editions.number_of_pages,editions.language,editions.cover_i";
    const [hardcover, vietnamese, english, openLibrary] =
      await Promise.allSettled([
        hardcoverSearch({ query: term }),
        fetchJson(google + "&langRestrict=vi"),
        fetchJson(google + "&langRestrict=en"),
        fetchJson(open),
      ]);
    if (version !== searchVersion || !dialog.isConnected) return;
    const entries = [],
      seen = new Set();
    if (
      hardcover.status === "fulfilled" &&
      Array.isArray(hardcover.value.data)
    ) {
      entries.push(...hardcover.value.data);
    }
    const addGoogle = (result) => {
      if (result.status !== "fulfilled") return;
      for (const item of result.value.items || []) {
        if (!item.id || seen.has("g:" + item.id)) continue;
        seen.add("g:" + item.id);
        entries.push({
          source: "Google Books",
          id: item.id,
          info: item.volumeInfo || {},
        });
      }
    };
    addGoogle(vietnamese);
    addGoogle(english);
    if (openLibrary.status === "fulfilled") {
      for (const work of openLibrary.value.docs || []) {
        for (const edition of work.editions?.docs || []) {
          if (!edition.key || seen.has("o:" + edition.key)) continue;
          seen.add("o:" + edition.key);
          const langs = edition.language || [];
          const languageCodes = langs
            .map((x) => (typeof x === "string" ? x : x.key?.split("/").pop()))
            .filter(Boolean);
          if (
            languageCodes.length &&
            !languageCodes.some((code) => /^(vi|vie|en|eng)$/i.test(code))
          )
            continue;
          entries.push({
            source: "Open Library",
            info: {
              title: edition.title || work.title,
              authors: work.author_name || [],
              categories: (work.subject || []).slice(0, 3),
              publisher: (edition.publisher || [])[0],
              publishedDate: edition.publish_date,
              language: languageCodes.join(", "),
              pageCount: edition.number_of_pages,
              imageLinks: {
                thumbnail: edition.cover_i
                  ? "https://covers.openlibrary.org/b/id/" +
                    edition.cover_i +
                    "-M.jpg"
                  : "",
              },
              workKey: work.key,
              editionKey: edition.key,
              industryIdentifiers: (edition.isbn || []).map((identifier) => ({
                type: identifier.length === 13 ? "ISBN_13" : "ISBN_10",
                identifier,
              })),
            },
          });
        }
      }
    }
    if (!entries.length) {
      status.textContent = [vietnamese, english, openLibrary].every(
        (r) => r.status === "rejected",
      )
        ? "Không kết nối được nguồn sách. Kiểm tra mạng hoặc nhập thủ công."
        : "Không tìm thấy ấn bản. Thử ISBN hoặc tên sách khác; có thể nhập thủ công.";
      return;
    }
    status.textContent =
      hardcover.status === "rejected"
        ? "Hardcover: " +
          (hardcover.reason?.message || "Không kết nối được") +
          " Đang hiển thị nguồn khác."
        : "Hardcover: " +
          (hardcover.value.data?.length || 0) +
          " kết quả. Chọn đúng ấn bản tiếng Việt hoặc tiếng Anh.";
    for (const entry of entries) {
      const info = entry.info;
      const identifiers = info.industryIdentifiers || [];
      const displayIsbn =
        identifiers.find((x) => x.type === "ISBN_13")?.identifier ||
        identifiers[0]?.identifier ||
        "";
      const button = document.createElement("button");
      button.type = "button";
      button.className = "metadata-result";
      const cover = document.createElement("div");
      cover.className = "metadata-cover";
      const coverUrl = (info.imageLinks?.thumbnail || "").replace(
        /^http:/,
        "https:",
      );
      if (coverUrl.startsWith("https://")) {
        const image = document.createElement("img");
        image.alt = "";
        image.referrerPolicy = "no-referrer";
        image.src = coverUrl;
        cover.append(image);
      } else cover.textContent = "📖";
      const content = document.createElement("span");
      const title = document.createElement("strong");
      title.textContent = info.title || "Không có tên";
      const author = document.createElement("span");
      author.textContent = (info.authors || []).join(", ") || "Chưa có tác giả";
      const meta = document.createElement("small");
      meta.textContent = [
        entry.source,
        info.language,
        info.publishedDate,
        info.publisher,
        info.pageCount ? info.pageCount + " trang" : "",
        displayIsbn ? "ISBN " + displayIsbn : "",
      ]
        .filter(Boolean)
        .join(" · ");
      content.append(title, author, meta);
      button.append(cover, content);
      button.onclick = async () => {
        for (const result of results.querySelectorAll("button"))
          result.disabled = true;
        status.textContent = "Đang tải thông tin chi tiết…";
        if (entry.id && /^[A-Za-z0-9_-]+$/.test(entry.id)) {
          try {
            const detail = await fetchJson(
              "https://www.googleapis.com/books/v1/volumes/" +
                encodeURIComponent(entry.id),
            );
            const fullInfo = detail.volumeInfo || {};
            Object.assign(info, fullInfo, {
              categories: fullInfo.categories?.length
                ? fullInfo.categories
                : info.categories,
            });
          } catch (_) {
            /* Keep the search result. */
          }
        }
        if (info.workKey && /^\/works\/OL\d+W$/.test(info.workKey)) {
          try {
            const details = await fetchJson(
              "https://openlibrary.org" + info.workKey + ".json",
            );
            info.description =
              typeof details.description === "string"
                ? details.description
                : details.description?.value || "";
            if (!info.categories?.length && details.subjects?.length)
              info.categories = details.subjects.slice(0, 3);
          } catch (_) {
            /* Work description is optional. */
          }
        }
        if (!info.categories?.length || !info.pageCount) {
          const matchedIsbn = (info.industryIdentifiers || [])
            .map((x) => x.identifier)
            .find((value) =>
              /^(?:97[89][0-9]{10}|[0-9]{9}[0-9Xx])$/.test(value || ""),
            );
          const editionPath = /^\/books\/OL[0-9]+M$/.test(info.editionKey || "")
            ? info.editionKey + ".json"
            : matchedIsbn
              ? "/isbn/" + encodeURIComponent(matchedIsbn) + ".json"
              : "";
          if (editionPath) {
            try {
              const edition = await fetchJson(
                "https://openlibrary.org" + editionPath,
              );
              if (
                !info.pageCount &&
                Number.isInteger(edition.number_of_pages) &&
                edition.number_of_pages > 0
              ) {
                info.pageCount = edition.number_of_pages;
              }
              const workKey = edition.works?.[0]?.key;
              if (
                !info.categories?.length &&
                /^\/works\/OL[0-9]+W$/.test(workKey || "")
              ) {
                const work = await fetchJson(
                  "https://openlibrary.org" + workKey + ".json",
                );
                if (Array.isArray(work.subjects))
                  info.categories = work.subjects.slice(0, 3);
              }
            } catch (_) {
              /* Edition metadata remains optional. */
            }
          }
        }
        if (version !== searchVersion || !dialog.isConnected) return;
        form.elements.title.value = info.title || "";
        form.elements.author.value = (info.authors || []).join(", ");
        form.elements.isbn.value =
          (info.industryIdentifiers || []).find((x) => x.type === "ISBN_13")
            ?.identifier ||
          (info.industryIdentifiers || [])[0]?.identifier ||
          "";
        form.elements.category.value = (info.categories || []).join(", ");
        form.elements.coverUrl.value = (
          info.imageLinks?.thumbnail ||
          info.imageLinks?.smallThumbnail ||
          ""
        ).replace(/^http:/, "https:");
        form.elements.pageCount.value = info.pageCount || "";
        form.elements.publisher.value = info.publisher || "";
        form.elements.publishedDate.value = info.publishedDate || "";
        form.elements.language.value = info.language || "";
        form.elements.description.value = info.description
          ? new DOMParser().parseFromString(info.description, "text/html").body
              .textContent
          : "";
        const missing = [
          ["ISBN", form.elements.isbn],
          ["thể loại", form.elements.category],
          ["số trang", form.elements.pageCount],
          ["nhà xuất bản", form.elements.publisher],
        ]
          .filter(([, field]) => !field.value)
          .map(([label]) => label);
        results.replaceChildren();
        status.textContent = missing.length
          ? "Nguồn chưa có: " +
            missing.join(", ") +
            ". Bạn có thể bổ sung thủ công trước khi lưu."
          : "Đã điền metadata. Kiểm tra ấn bản, vị trí và số bản trước khi lưu.";
      };
      results.append(button);
    }
  };
  form.onsubmit = async (event) => {
    event.preventDefault();
    const data = Object.fromEntries(new FormData(form));
    data.copies = Number(data.copies);
    data.pageCount = data.pageCount ? Number(data.pageCount) : 0;
    if (book) data.id = book.id;
    data.requestId = requestId;
    const submit = form.querySelector("[type=submit]");
    submit.disabled = true;
    try {
      await localAdminRequest("/admin/books", {
        method: "POST",
        body: JSON.stringify(data),
      });
      dialog.close();
      notify(
        book ? "Đã cập nhật thông tin sách." : "Đã thêm sách vào Firebase.",
      );
      await openPage("books");
    } catch (error) {
      status.textContent = error.message;
      submit.disabled = false;
    }
  };
  dialog.showModal();
}
window.approveLoan = async (id) => {
  if (!confirm("Xác nhận duyệt phiếu đặt sách?")) return;
  try {
    await bookhubCall({
      command: "approve",
      loanId: id,
      requestId: crypto.randomUUID(),
    });
    notify("Đã duyệt phiếu.");
    await openPage("loans");
  } catch (error) {
    notify(callableError(error));
  }
};
window.returnLoan = async (id) => {
  if (!confirm("Xác nhận đã nhận lại sách?")) return;
  try {
    await localAdminRequest("/admin/loans/return", {
      method: "POST",
      body: JSON.stringify({ loanId: id }),
    });
    notify("Đã ghi nhận trả sách và cập nhật tồn kho.");
    openPage("loans");
  } catch (error) {
    notify(callableError(error));
  }
};
window.checkoutLoan = async (id) => {
  if (!confirm("Xác nhận đã bàn giao sách cho độc giả?")) return;
  try {
    await localAdminRequest("/admin/loans/checkout", {
      method: "POST",
      body: JSON.stringify({ loanId: id }),
    });
    notify("Đã xác nhận bàn giao sách.");
    openPage("loans");
  } catch (error) {
    notify(callableError(error));
  }
};
function renderUsers() {
  const filtered = allUsers.filter((user) =>
    [user.email, user.displayName, user.phoneNumber, user.uid, user.role]
      .join(" ")
      .toLowerCase()
      .includes(query.toLowerCase()),
  );
  const rows = filtered
    .map(
      (user) => `
    <tr>
      <td><strong>${escapeHtml(user.email || "Không có email")}</strong><small class="table-sub">${escapeHtml(user.displayName || user.phoneNumber || "Tài khoản SmartLib")}</small></td>
      <td><span class="pill">${escapeHtml(roleLabel(user.role))}</span></td>
      <td>${user.disabled ? '<span class="pill warn">Đã khóa</span>' : '<span class="pill">Đang hoạt động</span>'}</td>
      <td>${user.emailVerified ? "Đã xác minh" : "Chưa xác minh"}</td>
      <td>${escapeHtml(user.creationTime ? new Date(user.creationTime).toLocaleDateString("vi-VN") : "—")}</td>
      <td><code title="${escapeHtml(user.uid)}">${escapeHtml(user.uid.slice(0, 14))}…</code></td>
      <td class="row-actions">
        <select aria-label="Vai trò" onchange="changeRole('${escapeHtml(user.uid)}',this.value)" ${user.uid === currentUser?.uid ? "disabled" : ""}>
          <option value="reader" ${user.role === "reader" ? "selected" : ""}>Độc giả</option>
          <option value="librarian" ${user.role === "librarian" ? "selected" : ""}>Thủ thư</option>
          <option value="admin" ${user.role === "admin" ? "selected" : ""}>Quản trị viên</option>
        </select>
        <button onclick="toggleUser('${escapeHtml(user.uid)}',${!user.disabled})" ${user.uid === currentUser?.uid ? "disabled" : ""}>${user.disabled ? "Mở khóa" : "Khóa"}</button>
      </td>
    </tr>`,
    )
    .join("");
  $("content").innerHTML = `
    <section class="hero"><small>SMARTLIB · USER ACCESS</small><h2>Quản lý tài khoản</h2><p>Xem tài khoản Firebase Authentication, tìm kiếm theo email hoặc UID, cập nhật vai trò và trạng thái.</p><button class="hero-action" onclick="openCreateUser()">＋ Thêm tài khoản</button></section>
    <div class="stats">
      <div class="card stat"><span class="symbol">♙</span><strong>${allUsers.length}</strong>Tổng tài khoản</div>
      <div class="card stat"><span class="symbol">♛</span><strong>${allUsers.filter((user) => user.role === "admin").length}</strong>Quản trị viên</div>
      <div class="card stat"><span class="symbol">▤</span><strong>${allUsers.filter((user) => user.role === "librarian").length}</strong>Thủ thư</div>
      <div class="card stat"><span class="symbol">●</span><strong>${allUsers.filter((user) => !user.disabled).length}</strong>Đang hoạt động</div>
    </div>
    <section class="card">
      <div class="toolbar"><h2>Danh sách tài khoản</h2><button id="refreshUsers">↻ Làm mới</button></div>
      <div class="scroll"><table><thead><tr><th>Tài khoản</th><th>Vai trò</th><th>Trạng thái</th><th>Xác minh email</th><th>Ngày tạo</th><th>UID</th><th>Thao tác</th></tr></thead><tbody>${rows || '<tr><td colspan="7" class="empty">Không tìm thấy tài khoản</td></tr>'}</tbody></table></div>
    </section>`;
  $("refreshUsers").onclick = loadUsers;
}

async function fetchUsers() {
  let pageToken;
  const users = [];
  do {
    const params = pageToken
      ? "?pageToken=" + encodeURIComponent(pageToken)
      : "";
    const result = await localAdminRequest("/admin/users" + params);
    users.push(...result.users);
    pageToken = result.nextPageToken;
  } while (pageToken);
  return users;
}

async function loadUsers() {
  $("content").innerHTML =
    '<section class="card loading">Đang tải tài khoản Firebase…</section>';
  try {
    allUsers = await fetchUsers();
    renderUsers();
  } catch (error) {
    $("content").innerHTML =
      `<section class="card error-card"><h2>Không tải được tài khoản</h2><p>${escapeHtml(callableError(error))}</p><button onclick="loadUsers()">Thử lại</button></section>`;
  }
}

window.loadUsers = loadUsers;
window.changeRole = async (uid, role) => {
  try {
    await localAdminRequest("/admin/users/role", {
      method: "POST",
      body: JSON.stringify({ uid, role }),
    });
    notify(
      "Đã cập nhật vai trò. Tài khoản đó cần đăng nhập lại để nhận quyền mới.",
    );
    await loadUsers();
  } catch (error) {
    notify(callableError(error));
    await loadUsers();
  }
};
window.toggleUser = async (uid, disabled) => {
  const user = allUsers.find((item) => item.uid === uid);
  if (
    !user ||
    !confirm(`${disabled ? "Khóa" : "Mở khóa"} tài khoản ${user.email || uid}?`)
  )
    return;
  try {
    await localAdminRequest("/admin/users/disabled", {
      method: "POST",
      body: JSON.stringify({ uid, disabled }),
    });
    notify(disabled ? "Đã khóa tài khoản." : "Đã mở khóa tài khoản.");
    await loadUsers();
  } catch (error) {
    notify(callableError(error));
  }
};
window.openCreateUser = () => $("createUserModal").showModal();

$("loginForm").onsubmit = async (event) => {
  event.preventDefault();
  $("loginError").textContent = "";
  const form = event.currentTarget;
  const submit = form.querySelector('button[type="submit"]');
  const data = new FormData(form);
  submit.disabled = true;
  submit.textContent = "Đang đăng nhập…";
  try {
    await signInWithEmailAndPassword(
      auth,
      data.get("email"),
      data.get("password"),
    );
  } catch (error) {
    $("loginError").textContent =
      error.code === "auth/invalid-credential"
        ? "Email hoặc mật khẩu không đúng."
        : error.message;
  } finally {
    submit.disabled = false;
    submit.textContent = "Đăng nhập";
  }
};
$("signOut").onclick = () => signOut(auth);
$("search").oninput = (event) => {
  query = event.target.value;
  if (currentPage === "users") renderUsers();
};
$("theme").onclick = () => {
  document.body.classList.toggle("dark");
  localStorage.setItem(
    "sl-theme",
    document.body.classList.contains("dark") ? "dark" : "light",
  );
};
$("createCancel").onclick = () => $("createUserModal").close();
$("createUserForm").onsubmit = async (event) => {
  event.preventDefault();
  const form = event.currentTarget;
  const data = new FormData(form);
  try {
    const credential = await createUserWithEmailAndPassword(
      secondaryAuth,
      data.get("email"),
      data.get("password"),
    );
    try {
      await localAdminRequest("/admin/users/role", {
        method: "POST",
        body: JSON.stringify({
          uid: credential.user.uid,
          role: data.get("role"),
        }),
      });
      await sendEmailVerification(credential.user);
    } catch (error) {
      throw new Error(
        "Đã tạo tài khoản nhưng chưa hoàn tất cấp quyền hoặc gửi email xác minh. Kiểm tra tài khoản trong danh sách. " +
          callableError(error),
      );
    } finally {
      await signOut(secondaryAuth);
    }
    $("createUserModal").close();
    form.reset();
    notify("Đã tạo tài khoản và gán vai trò.");
    await loadUsers();
  } catch (error) {
    notify(callableError(error));
  }
};

$("initialAdminButton").onclick = async () => {
  const button = $("initialAdminButton");
  button.disabled = true;
  try {
    await bootstrapInitialAdmin();
    await signOut(auth);
    $("loginError").textContent =
      "Đã cấp quyền quản trị viên. Vui lòng đăng nhập lại.";
  } catch (error) {
    $("loginError").textContent = callableError(error);
  } finally {
    button.disabled = false;
  }
};

if (localStorage.getItem("sl-theme") === "dark")
  document.body.classList.add("dark");
onAuthStateChanged(auth, async (user) => {
  currentUser = user;
  $("authGate").hidden = false;
  $("adminApp").hidden = true;
  $("initialAdminButton").hidden = true;
  if (!user) return;
  try {
    const token = await user.getIdTokenResult(true);
    if (token.claims.email_verified !== true) {
      await signOut(auth);
      $("loginError").textContent =
        "Hãy xác minh email trong app Android trước khi đăng nhập web.";
      return;
    }
    currentRole = token.claims.role || "reader";
    if (!["admin", "librarian"].includes(currentRole)) {
      $("authGate").hidden = false;
      $("adminApp").hidden = true;
      if (user.uid === initialAdminUid) {
        $("loginError").textContent =
          "Tài khoản chủ dự án chưa có quyền quản trị viên. Chọn nút bên dưới để khởi tạo.";
        $("initialAdminButton").hidden = false;
        return;
      }
      await signOut(auth);
      $("loginError").textContent =
        "Trang quản lý dành cho quản trị viên và thủ thư.";
      return;
    }
    $("authGate").hidden = true;
    $("adminApp").hidden = false;
    $("roleLabel").textContent = roleLabel(currentRole);
    $("search").hidden = true;
    await openPage("overview");
  } catch (error) {
    notify(callableError(error));
  }
});
