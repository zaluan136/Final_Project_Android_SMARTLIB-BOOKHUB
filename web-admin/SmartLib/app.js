const $ = (id) => document.getElementById(id),
  esc = (s) =>
    String(s).replace(
      /[&<>"']/g,
      (c) =>
        ({
          "&": "&amp;",
          "<": "&lt;",
          ">": "&gt;",
          '"': "&quot;",
          "'": "&#39;",
        })[c],
    );
const dict = {
  vi: [
    "Tổng quan",
    "Quản lý sách",
    "Độc giả",
    "Mượn / Trả",
    "Báo cáo",
    "Cài đặt",
    "Quản trị viên",
    "Tìm kiếm...",
    "Chào mừng trở lại, Admin!",
    "Theo dõi hoạt động và quản lý thư viện thông minh tại một nơi.",
    "Thêm sách",
    "Tổng số sách",
    "Độc giả",
    "Đang mượn",
    "Quá hạn",
    "Lượt mượn theo tháng",
    "Tình trạng sách",
    "Có sẵn",
    "Đang mượn",
    "Bảo trì",
    "Sách trong thư viện",
    "Tên sách",
    "Tác giả",
    "Thể loại",
    "Trạng thái",
    "Thao tác",
    "Sửa",
    "Xóa",
    "Thêm mới",
    "Hủy",
    "Lưu",
    "Tên độc giả",
    "Email",
    "Ngày trả",
    "Trả sách",
    "Đã trả",
    "Giao diện",
    "Ngôn ngữ",
    "Đã lưu",
    "Không có kết quả",
    "Cảnh báo quá hạn",
    "Xác nhận xóa?",
    "Dữ liệu minh họa",
    "Sáng / Tối",
    "Mượn sách",
    "Chưa trả",
  ],
  en: [
    "Overview",
    "Books",
    "Readers",
    "Loans / Returns",
    "Reports",
    "Settings",
    "Administrator",
    "Search...",
    "Welcome back, Admin!",
    "Monitor and manage your smart library in one place.",
    "Add book",
    "Total books",
    "Readers",
    "Borrowed",
    "Overdue",
    "Monthly loans",
    "Book availability",
    "Available",
    "Borrowed",
    "Maintenance",
    "Library books",
    "Book title",
    "Author",
    "Category",
    "Status",
    "Actions",
    "Edit",
    "Delete",
    "Add new",
    "Cancel",
    "Save",
    "Reader name",
    "Email",
    "Due date",
    "Return book",
    "Returned",
    "Appearance",
    "Language",
    "Saved",
    "No results",
    "Overdue alerts",
    "Confirm deletion?",
    "Demo data",
    "Light / Dark",
    "Borrow book",
    "Not returned",
  ],
};
let lang = localStorage.getItem("sl-lang") || "vi",
  page = 0,
  query = "",
  edit = null;
const t = (i) => dict[lang][i],
  load = (k, d) => {
    try {
      return JSON.parse(localStorage.getItem(k)) || d;
    } catch {
      return d;
    }
  };
let books = load("sl-books", [
    {
      id: 1,
      name: "Dế Mèn phiêu lưu ký",
      author: "Tô Hoài",
      category: "Văn học",
      status: 0,
    },
    {
      id: 2,
      name: "Clean Code",
      author: "Robert C. Martin",
      category: "Công nghệ",
      status: 1,
    },
    {
      id: 3,
      name: "Nhà giả kim",
      author: "Paulo Coelho",
      category: "Văn học",
      status: 0,
    },
    {
      id: 4,
      name: "Đắc nhân tâm",
      author: "Dale Carnegie",
      category: "Kỹ năng",
      status: 2,
    },
    {
      id: 5,
      name: "The Design of Everyday Things",
      author: "Don Norman",
      category: "Thiết kế",
      status: 0,
    },
  ]),
  readers = load("sl-readers", [
    { id: 1, name: "Nguyễn Minh Anh", email: "minhanh@example.com" },
    { id: 2, name: "Trần Gia Huy", email: "giahuy@example.com" },
  ]),
  loans = load("sl-loans", [
    { id: 1, book: 2, reader: 1, due: "2026-11-20", returned: false },
  ]);
const persist = () => {
  for (const [k, v] of Object.entries({ books, readers, loans }))
    localStorage.setItem("sl-" + k, JSON.stringify(v));
};
const overdue = (l) =>
  !l.returned && l.due < new Date().toLocaleDateString("en-CA");
const icons = ["⌂", "▤", "♙", "⇄", "▥", "⚙"];
const matches = (o) =>
  Object.values(o).join(" ").toLowerCase().includes(query.toLowerCase());
function table(headers, rows) {
  return `<div class="scroll"><table><thead><tr>${headers.map((i) => `<th>${t(i)}</th>`).join("")}</tr></thead><tbody>${rows.length ? rows.map((r) => `<tr>${r.map((c) => `<td>${c}</td>`).join("")}</tr>`).join("") : `<tr><td colspan="${headers.length}">${t(39)}</td></tr>`}</tbody></table></div>`;
}
const btn = (label, action) =>
  `<button onclick="${action}">${t(label)}</button>`;
function bookTable() {
  return table(
    [21, 22, 23, 24, 25],
    books
      .filter(matches)
      .map((b) => [
        esc(b.name),
        esc(b.author),
        esc(b.category),
        `<span class="pill ${b.status ? "warn" : ""}">${t(17 + b.status)}</span>`,
        btn(26, `openForm('books',${b.id})`) +
          btn(27, `remove('books',${b.id})`),
      ]),
  );
}
function charts() {
  let vals = [35, 62, 48, 85, 68, 93, 74, 110, 85, 125, 102, 90],
    available = books.filter((b) => b.status === 0).length,
    borrowed = books.filter((b) => b.status === 1).length,
    a = (100 * available) / (books.length || 1),
    b = a + (100 * borrowed) / (books.length || 1);
  return `<div class="layout"><section class="card"><h2>${t(15)} <small>· ${t(42)}</small></h2><div class="bars">${vals.map((v, i) => `<div class="barcol"><div class="bar" title="${v}" style="height:${v}px"></div>${i + 1}</div>`).join("")}</div></section><section class="card"><h2>${t(16)}</h2><div class="chart-segments" role="img" aria-label="${t(16)}"><span style="width:${a}%"></span><span style="width:${b - a}%"></span><span style="width:${books.length ? 100 - b : 0}%"></span></div><p><strong>${books.length}</strong> ${t(11)}</p><div class="legend">🔵 ${t(17)} · ${available}　🟢 ${t(18)} · ${borrowed}　🟠 ${t(19)} · ${books.length - available - borrowed}</div></section></div>`;
}
function render() {
  document.documentElement.lang = lang;
  $("nav").innerHTML = icons
    .map(
      (ic, i) =>
        `<button class="${page === i ? "active" : ""}" onclick="go(${i})" title="${t(i)}"><i>${ic}</i><span>${t(i)}</span></button>`,
    )
    .join("");
  $("title").textContent = t(page);
  $("search").placeholder = t(7);
  document.querySelector("[data-t=role]").textContent = t(6);
  $("count").textContent = loans.filter(overdue).length;
  $("cancel").textContent = t(29);
  $("save").textContent = t(30);
  let html = "";
  const section = (title, action, body) =>
    `<section class="card"><div class="toolbar"><h2>${t(title)}</h2>${action}</div>${body}</section>`;
  const add = (k) =>
    `<button class="primary" onclick="openForm('${k}')">＋ ${t(28)}</button>`;
  if (page === 0) {
    html = `<div class="hero"><small>SMART LIBRARY · ${t(42)}</small><h2>${t(8)}</h2><p>${t(9)}</p><button onclick="openForm('books')">＋ ${t(10)}</button></div><div class="stats">${[books.length, readers.length, loans.filter((l) => !l.returned).length, loans.filter(overdue).length].map((n, i) => `<div class="card stat"><span class="symbol">${["▤", "♙", "⇄", "◷"][i]}</span><strong>${n}</strong>${t(11 + i)}</div>`).join("")}</div>${charts()}${section(20, add("books"), bookTable())}`;
  }
  if (page === 1) html = section(20, add("books"), bookTable());
  if (page === 2)
    html = section(
      2,
      add("readers"),
      table(
        [31, 32, 25],
        readers
          .filter(matches)
          .map((r) => [
            esc(r.name),
            esc(r.email),
            btn(26, `openForm('readers',${r.id})`) +
              btn(27, `remove('readers',${r.id})`),
          ]),
      ),
    );
  if (page === 3)
    html = section(
      3,
      add("loans"),
      table(
        [21, 31, 33, 24, 25],
        loans
          .filter((l) =>
            matches({
              ...l,
              name: books.find((b) => b.id === l.book)?.name,
              reader: readers.find((r) => r.id === l.reader)?.name,
            }),
          )
          .map((l) => [
            esc(books.find((b) => b.id === l.book)?.name || "—"),
            esc(readers.find((r) => r.id === l.reader)?.name || "—"),
            esc(l.due),
            `<span class="pill ${l.returned ? "" : "warn"}">${t(l.returned ? 35 : overdue(l) ? 14 : 45)}</span>`,
            l.returned ? "—" : btn(34, `returnBook(${l.id})`),
          ]),
      ),
    );
  if (page === 4) html = charts();
  if (page === 5)
    html = section(
      5,
      "",
      `<p>${t(36)}: <button onclick="toggleTheme()">${t(43)}</button></p><br><p>${t(37)}: <button onclick="setLang('vi')">Tiếng Việt</button> <button onclick="setLang('en')">English</button></p>`,
    );
  $("content").innerHTML = html;
}
function go(p) {
  page = p;
  query = "";
  $("search").value = "";
  render();
}
function toggleTheme() {
  document.body.classList.toggle("dark");
  localStorage.setItem(
    "sl-theme",
    document.body.classList.contains("dark") ? "dark" : "light",
  );
}
function setLang(l) {
  lang = l;
  localStorage.setItem("sl-lang", l);
  render();
}
$("theme").onclick = toggleTheme;
$("lang").onclick = () => setLang(lang === "vi" ? "en" : "vi");
$("search").oninput = (e) => {
  query = e.target.value;
  render();
};
$("bell").onclick = () => {
  go(3);
  notify(t(40) + ": " + loans.filter(overdue).length);
};
function notify(s) {
  $("toast").textContent = s;
  $("toast").style.display = "block";
  clearTimeout(window.tt);
  window.tt = setTimeout(() => ($("toast").style.display = "none"), 2500);
}
function openForm(kind, id) {
  const arr = { books, readers, loans }[kind],
    o = arr.find((x) => x.id === id) || {};
  edit = { kind, id };
  $("modalTitle").textContent = t(id ? 26 : kind === "loans" ? 44 : 28);
  const field = (key, label, type = "text") =>
    `<label>${t(label)}<input required name="${key}" type="${type}" value="${esc(o[key] || "")}"></label>`;
  const select = (key, label, options) =>
    `<label>${t(label)}<select required name="${key}">${options.map(([v, n]) => `<option value="${v}" ${o[key] === v ? "selected" : ""}>${esc(n)}</option>`).join("")}</select></label>`;
  $("fields").innerHTML =
    kind === "books"
      ? field("name", 21) +
        field("author", 22) +
        field("category", 23) +
        select("status", 24, [
          [0, t(17)],
          [2, t(19)],
          ...(o.status === 1 ? [[1, t(18)]] : []),
        ])
      : kind === "readers"
        ? field("name", 31) + field("email", 32, "email")
        : select(
            "book",
            21,
            books.filter((b) => b.status === 0).map((b) => [b.id, b.name]),
          ) +
          select(
            "reader",
            31,
            readers.map((r) => [r.id, r.name]),
          ) +
          field("due", 33, "date");
  $("modal").showModal();
}
$("cancel").onclick = () => $("modal").close();
$("form").onsubmit = (e) => {
  e.preventDefault();
  let o = Object.fromEntries(new FormData(e.target)),
    { kind, id } = edit,
    arr = { books, readers, loans }[kind];
  if (kind === "books") o.status = Number(o.status);
  if (kind === "loans") {
    o.book = Number(o.book);
    o.reader = Number(o.reader);
    let b = books.find((b) => b.id === o.book);
    if (!b || b.status !== 0 || !readers.some((r) => r.id === o.reader)) return;
    b.status = 1;
    o.returned = false;
  }
  if (id)
    Object.assign(
      arr.find((x) => x.id === id),
      o,
    );
  else arr.push({ ...o, id: Date.now() });
  persist();
  $("modal").close();
  render();
  notify(t(38));
};
function remove(kind, id) {
  if (loans.some((l) => (kind === "books" ? l.book === id : l.reader === id))) {
    notify(
      lang === "vi"
        ? "Không thể xóa vì có lịch sử mượn sách."
        : "Cannot delete: loan history exists.",
    );
    return;
  }
  if (!confirm(t(41))) return;
  let a = kind === "books" ? books : readers;
  a.splice(
    a.findIndex((x) => x.id === id),
    1,
  );
  persist();
  render();
}
function returnBook(id) {
  let l = loans.find((x) => x.id === id);
  l.returned = true;
  let b = books.find((b) => b.id === l.book);
  if (b) b.status = 0;
  persist();
  render();
  notify(t(38));
}
if (localStorage.getItem("sl-theme") === "dark")
  document.body.classList.add("dark");
render();
