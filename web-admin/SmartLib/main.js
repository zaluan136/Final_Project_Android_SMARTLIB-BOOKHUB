import { analyticsReady, auth, secondaryAuth, db } from "./firebase.js";
import { collection, getDocs, limit, query as firestoreQuery } from "firebase/firestore";
import { createUserWithEmailAndPassword, onAuthStateChanged, signInWithEmailAndPassword, signOut } from "firebase/auth";
import { getFunctions, httpsCallable } from "firebase/functions";

void analyticsReady;
const localAdminApi = "http://127.0.0.1:4174";
const initialAdminUid = "LEwIwniRIhcl8XzzvZnkwn55uVu1";
const bootstrapInitialAdmin = httpsCallable(getFunctions(auth.app, "asia-southeast1"), "bootstrapInitialAdmin");
const $ = (id) => document.getElementById(id);
const escapeHtml = (value) => String(value ?? "").replace(/[&<>"']/g, (char) => ({
  "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
}[char]));
let allUsers = [];
let currentUser = null;
let query = "";

const roleLabel = (role) => ({admin:"Quản trị viên", librarian:"Thủ thư", reader:"Độc giả"}[role] || role);
const notify = (message) => {
  $("toast").textContent = message;
  $("toast").style.display = "block";
  clearTimeout(window.toastTimer);
  window.toastTimer = setTimeout(() => { $("toast").style.display = "none"; }, 2800);
};
async function localAdminRequest(path, options = {}) {
  if (!options.method && (path === "/admin/books" || path === "/admin/loans")) {
    const name = path === "/admin/books" ? "books" : "loans";
    const snapshot = await getDocs(firestoreQuery(collection(db, name), limit(500)));
    return { [name]: snapshot.docs.map(doc => ({ id: doc.id, ...doc.data() })) };
  }
  const token = await auth.currentUser.getIdToken();
  let response;
  try {
    response = await fetch(localAdminApi + path, {
      ...options,
      headers: {"Content-Type":"application/json", "Authorization":`Bearer ${token}`, ...(options.headers || {})}
    });
  } catch (error) {
    throw new Error('Không kết nối được API quản trị tại máy này (cổng 4174). Hãy khởi động local-admin-server và mở web tại http://localhost:5173.');
  }
  const result = await response.json();
  if (!response.ok) throw new Error(result.error || "Local admin API request failed");
  return result;
}
const callableError = (error) => error.message || "Có lỗi xảy ra. Vui lòng thử lại.";

let currentPage = "users";
function setupNav(){
  const items=[["overview","⌂","Tổng quan"],["books","▤","Quản lý sách"],["loans","⇄","Mượn và trả"],["users","♙","Tài khoản"]];
  $("nav").innerHTML=items.map(item=>'<button class="'+(currentPage===item[0]?'active':'')+'" data-page="'+item[0]+'" title="'+item[2]+'" aria-label="'+item[2]+'"><i>'+item[1]+'</i><span>'+item[2]+'</span></button>').join("");
  $("nav").querySelectorAll("[data-page]").forEach(button=>button.onclick=()=>openPage(button.dataset.page));
}
async function openPage(page){
  currentPage=page;setupNav();
  $("search").hidden = page !== "users";
  $("title").textContent=({overview:"Tổng quan",books:"Quản lý sách",loans:"Mượn và trả",users:"Quản lý tài khoản"})[page];
  if(page==="users")return loadUsers();
  if(page==="books"||page==="loans"){
    $("content").innerHTML='<section class="card loading">Đang tải dữ liệu thư viện…</section>';
    try{
      const path=page==="books"?"/admin/books":"/admin/loans";
      const result=await localAdminRequest(path);
      const items=page==="books"?result.books:result.loans;
      const headers=page==="books"?["Tên sách","Tác giả","Thể loại","Kệ","Có sẵn / Tổng"]:["Sách","Người mượn","Ngày tạo","Hạn trả","Trạng thái"];
      let rows;
      if(page==="books"){
        rows=items.filter(x=>!x.archived).map(x=>'<tr><td>'+escapeHtml(x.title)+'</td><td>'+escapeHtml(x.author)+'</td><td>'+escapeHtml(x.category||"—")+'</td><td>'+escapeHtml(x.shelf||"—")+'</td><td>'+x.available+' / '+x.copies+'</td></tr>').join("");
      }else{
        const today=Math.floor((Date.now()+7*3600000)/86400000);
        rows=items.map(x=>{
          const due=x.dueDay?new Date(x.dueDay*86400000-7*3600000).toLocaleDateString("vi-VN"):"—";
          const created=x.createdAt?.seconds?new Date(x.createdAt.seconds*1000).toLocaleDateString("vi-VN"):"—";
          const late=x.status==="BORROWED"&&x.dueDay<today;
          const action=x.status==="BORROWED"?'<button onclick="returnLoan(\''+escapeHtml(x.id)+'\')">Ghi nhận trả</button>':"—";
          return '<tr><td>'+escapeHtml(x.title||"—")+'</td><td>'+escapeHtml(x.readerName||x.readerId||"—")+'<small class="table-sub">'+escapeHtml(x.readerEmail||"")+'</small></td><td>'+created+'</td><td>'+due+'</td><td><span class="pill '+(late?"warn":"")+'">'+(late?"Quá hạn":escapeHtml(x.status||"—"))+'</span></td><td>'+action+'</td></tr>';
        }).join("");
      }
      $("content").innerHTML='<section class="card"><div class="toolbar"><h2>'+ (page==="books"?"Danh mục sách":"Phiếu mượn và trả")+'</h2>'+(page==="books"?'<button class="primary" onclick="addBook()">＋ Thêm sách</button>':'')+'<button id="refreshData">↻ Làm mới</button></div><div class="scroll"><table><thead><tr>'+headers.map(x=>'<th>'+x+'</th>').join("")+(page==="loans"?"<th>Thao tác</th>":"")+'</tr></thead><tbody>'+(rows||'<tr><td colspan="7" class="empty">Chưa có dữ liệu</td></tr>')+'</tbody></table></div></section>';
      $("refreshData").onclick=()=>openPage(page);
    }catch(error){$("content").innerHTML='<section class="card error-card"><h2>Không tải được dữ liệu</h2><p>'+escapeHtml(error.message)+'</p><button onclick="openPage(\''+page+'\')">Thử lại</button></section>';}
    return;
  }
  try{
    const [bookResult,loanResult,users]=await Promise.all([localAdminRequest("/admin/books"),localAdminRequest("/admin/loans"),fetchUsers()]);
    allUsers=users;
    const borrowed=loanResult.loans.filter(x=>x.status==="BORROWED").length;
    const overdue=loanResult.loans.filter(x=>x.status==="BORROWED"&&x.dueDay<Math.floor((Date.now()+7*3600000)/86400000)).length;
    $("content").innerHTML='<section class="hero"><small>SMARTLIB · LIBRARY OPERATIONS</small><h2>Trung tâm quản lý thư viện</h2><p>Theo dõi sách, người mượn, hạn trả và tài khoản.</p></section><div class="stats"><button class="card stat nav-stat" onclick="openPage(\'books\')"><span class="symbol">▤</span><strong>'+bookResult.books.filter(x=>!x.archived).length+'</strong>Đầu sách (tối đa 500)</button><button class="card stat nav-stat" onclick="openPage(\'loans\')"><span class="symbol">⇄</span><strong>'+borrowed+'</strong>Đang mượn (tối đa 500 phiếu)</button><button class="card stat nav-stat" onclick="openPage(\'loans\')"><span class="symbol">◷</span><strong>'+overdue+'</strong>Quá hạn (tối đa 500 phiếu)</button><button class="card stat nav-stat" onclick="openPage(\'users\')"><span class="symbol">♙</span><strong>'+allUsers.length+'</strong>Tài khoản</button></div><section class="card"><h2>Chức năng quản trị</h2><div class="toolbar"><button onclick="openPage(\'books\')">Quản lý sách</button><button onclick="openPage(\'loans\')">Theo dõi mượn và trả</button><button onclick="openPage(\'users\')">Quản lý tài khoản và role</button></div></section>';
  }catch(error){$("content").innerHTML='<section class="card error-card"><h2>Không tải được dữ liệu</h2><p>'+escapeHtml(error.message)+'</p></section>';}
}
window.openPage=openPage;
window.addBook = () => {
  const dialog = document.createElement('dialog');
  dialog.innerHTML = `<form id="bookForm"><h2>Thêm sách</h2>
    <label>Tìm theo tên sách hoặc ISBN<input id="bookQuery" placeholder="Nhập tên sách hoặc ISBN"></label>
    <button type="button" id="bookSearch">Tìm thông tin sách</button>
    <p id="bookSearchStatus" role="status"></p><div id="bookResults"></div>
    <label>Tên sách<input name="title" required maxlength="200"></label>
    <label>Tác giả<input name="author" required maxlength="200"></label>
    <label>ISBN<input name="isbn"></label><label>Thể loại<input name="category"></label>
    <label>Ảnh bìa (URL)<input name="coverUrl" type="url"></label><label>Số trang<input name="pageCount" type="number" min="0"></label><label>Tóm tắt<textarea name="description"></textarea></label>
    <label>Vị trí kệ<input name="shelf"></label><label>Số bản<input name="copies" type="number" min="1" max="999" value="1" required></label>
    <div class="actions"><button type="button" id="bookCancel">Hủy</button><button class="primary" type="submit">Thêm sách</button></div></form>`;
  document.body.append(dialog);
  const form = dialog.querySelector('#bookForm');
  const status = dialog.querySelector('#bookSearchStatus');
  const results = dialog.querySelector('#bookResults');
  dialog.querySelector('#bookCancel').onclick = () => dialog.close();
  dialog.addEventListener('close', () => dialog.remove());
  dialog.querySelector('#bookSearch').onclick = async () => {
    const term = dialog.querySelector('#bookQuery').value.trim();
    if (!term) { status.textContent = 'Nhập tên sách hoặc ISBN.'; return; }
    status.textContent = 'Đang tìm thông tin sách…'; results.replaceChildren();
    try {
      let data;
      try {
        const response = await fetch('https://www.googleapis.com/books/v1/volumes?q=' + encodeURIComponent(term) + '&maxResults=10');
        if (!response.ok) throw new Error('Google Books unavailable');
        data = await response.json();
      } catch (error) {
        const response = await fetch('https://openlibrary.org/search.json?q=' + encodeURIComponent(term) + '&limit=10');
        if (!response.ok) throw new Error('Open Library unavailable');
        const fallback = await response.json();
        data = {items: (fallback.docs || []).map(book => ({volumeInfo: {
          title: book.title, authors: book.author_name, categories: (book.subject || []).slice(0, 2), pageCount: book.number_of_pages_median, imageLinks: {thumbnail: book.cover_i ? 'https://covers.openlibrary.org/b/id/' + book.cover_i + '-M.jpg' : ''}, workKey: book.key,
          industryIdentifiers: (book.isbn || []).map(identifier => ({type: identifier.length === 13 ? 'ISBN_13' : 'ISBN_10', identifier}))
        }}))};
      }
      status.textContent = data.items?.length ? 'Chọn sách để điền thông tin:' : 'Không tìm thấy sách. Bạn có thể nhập thủ công.';
      for (const item of data.items || []) {
        const info = item.volumeInfo || {};
        const button = document.createElement('button'); button.type = 'button';
        button.textContent = (info.title || 'Không có tên') + ' — ' + (info.authors || []).join(', ');
        button.onclick = async () => {
          form.elements.title.value = info.title || '';
          form.elements.author.value = (info.authors || []).join(', ');
          form.elements.isbn.value = (info.industryIdentifiers || []).find(x => x.type === 'ISBN_13')?.identifier || (info.industryIdentifiers || [])[0]?.identifier || '';
          form.elements.category.value = (info.categories || []).join(', ');
          form.elements.coverUrl.value = (info.imageLinks?.thumbnail || '').replace(/^http:/, 'https:');
          form.elements.pageCount.value = info.pageCount || '';
          form.elements.description.value = info.description || '';
          if (info.workKey && /^\/works\/OL\d+W$/.test(info.workKey)) {
            try {
              const work = await fetch('https://openlibrary.org' + info.workKey + '.json');
              if (work.ok) { const details = await work.json(); form.elements.description.value = typeof details.description === 'string' ? details.description : details.description?.value || ''; }
            } catch (error) { /* Metadata can be entered manually. */ }
          }
          results.replaceChildren(); status.textContent = 'Đã điền thông tin. Kiểm tra và bổ sung vị trí, số bản.';
        };
        results.append(button);
      }
    } catch (error) { status.textContent = 'Không tải được metadata. Kiểm tra mạng hoặc nhập thủ công.'; }
  };
  form.onsubmit = async event => {
    event.preventDefault();
    const data = Object.fromEntries(new FormData(form)); data.copies = Number(data.copies);
    const submit = form.querySelector('[type=submit]'); submit.disabled = true;
    try { await localAdminRequest('/admin/books', {method:'POST', body:JSON.stringify(data)}); dialog.close(); notify('Đã thêm sách vào Firebase.'); await openPage('books'); }
    catch (error) { status.textContent = error.message; submit.disabled = false; }
  };
  dialog.showModal();
};
window.returnLoan=async id=>{if(!confirm("Xác nhận đã nhận lại sách?"))return;try{await localAdminRequest("/admin/loans/return",{method:"POST",body:JSON.stringify({loanId:id})});notify("Đã ghi nhận trả sách và cập nhật tồn kho.");openPage("loans");}catch(error){notify(error.message);}};
function renderUsers() {
  const filtered = allUsers.filter((user) =>
    [user.email, user.displayName, user.phoneNumber, user.uid, user.role]
      .join(" ").toLowerCase().includes(query.toLowerCase())
  );
  const rows = filtered.map((user) => `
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
          <option value="admin" ${user.role === "admin" ? "selected" : ""}>Admin</option>
        </select>
        <button onclick="toggleUser('${escapeHtml(user.uid)}',${!user.disabled})" ${user.uid === currentUser?.uid ? "disabled" : ""}>${user.disabled ? "Mở khóa" : "Khóa"}</button>
      </td>
    </tr>`).join("");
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
      <div class="scroll"><table><thead><tr><th>Tài khoản</th><th>Vai trò</th><th>Trạng thái</th><th>Email</th><th>Ngày tạo</th><th>User UID</th><th>Thao tác</th></tr></thead><tbody>${rows || '<tr><td colspan="7" class="empty">Không tìm thấy tài khoản</td></tr>'}</tbody></table></div>
    </section>`;
  $("refreshUsers").onclick = loadUsers;
}

async function fetchUsers() {
  let pageToken;
  const users = [];
  do {
    const params = pageToken ? "?pageToken=" + encodeURIComponent(pageToken) : "";
    const result = await localAdminRequest("/admin/users" + params);
    users.push(...result.users);
    pageToken = result.nextPageToken;
  } while (pageToken);
  return users;
}

async function loadUsers() {
  $("content").innerHTML = '<section class="card loading">Đang tải tài khoản Firebase…</section>';
  try {
    allUsers = await fetchUsers();
    renderUsers();
  } catch (error) {
    $("content").innerHTML = `<section class="card error-card"><h2>Không tải được tài khoản</h2><p>${escapeHtml(callableError(error))}</p><button onclick="loadUsers()">Thử lại</button></section>`;
  }
}

window.loadUsers = loadUsers;
window.changeRole = async (uid, role) => {
  try {
    await localAdminRequest("/admin/users/role", {method:"POST", body:JSON.stringify({uid,role})});
    notify("Đã cập nhật vai trò. Tài khoản đó cần đăng nhập lại để nhận quyền mới.");
    await loadUsers();
  } catch (error) { notify(callableError(error)); await loadUsers(); }
};
window.toggleUser = async (uid, disabled) => {
  const user = allUsers.find((item) => item.uid === uid);
  if (!user || !confirm(`${disabled ? "Khóa" : "Mở khóa"} tài khoản ${user.email || uid}?`)) return;
  try {
    await localAdminRequest("/admin/users/disabled", {method:"POST", body:JSON.stringify({uid,disabled})});
    notify(disabled ? "Đã khóa tài khoản." : "Đã mở khóa tài khoản.");
    await loadUsers();
  } catch (error) { notify(callableError(error)); }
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
    await signInWithEmailAndPassword(auth, data.get("email"), data.get("password"));
  } catch (error) {
    $("loginError").textContent = error.code === "auth/invalid-credential"
      ? "Email hoặc mật khẩu không đúng."
      : error.message;
  } finally {
    submit.disabled = false;
    submit.textContent = "Đăng nhập";
  }
};
$("signOut").onclick = () => signOut(auth);
$("search").oninput = (event) => { query = event.target.value; if (currentPage === "users") renderUsers(); };
$("theme").onclick = () => {
  document.body.classList.toggle("dark");
  localStorage.setItem("sl-theme", document.body.classList.contains("dark") ? "dark" : "light");
};
$("createCancel").onclick = () => $("createUserModal").close();
$("createUserForm").onsubmit = async (event) => {
  event.preventDefault();
  const form = event.currentTarget;
  const data = new FormData(form);
  try {
    const credential = await createUserWithEmailAndPassword(secondaryAuth, data.get("email"), data.get("password"));
    try {
      await localAdminRequest("/admin/users/role", {method:"POST", body:JSON.stringify({uid:credential.user.uid, role:data.get("role")})});
    } catch (error) {
      throw new Error("Đã tạo tài khoản nhưng chưa cấp được vai trò. Cập nhật vai trò trong danh sách tài khoản. " + callableError(error));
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
    $("loginError").textContent = "Đã cấp quyền admin. Vui lòng đăng nhập lại.";
  } catch (error) {
    $("loginError").textContent = callableError(error);
  } finally {
    button.disabled = false;
  }
};

if (localStorage.getItem("sl-theme") === "dark") document.body.classList.add("dark");
onAuthStateChanged(auth, async (user) => {
  currentUser = user;
  $("authGate").hidden = !!user;
  $("adminApp").hidden = !user;
  $("initialAdminButton").hidden = true;
  if (!user) return;
  try {
    const token = await user.getIdTokenResult(true);
    if (token.claims.role !== "admin") {
      $("authGate").hidden = false;
      $("adminApp").hidden = true;
      if (user.uid === initialAdminUid) {
        $("loginError").textContent = "Tài khoản chủ dự án chưa có role admin. Bấm nút bên dưới để khởi tạo.";
        $("initialAdminButton").hidden = false;
        return;
      }
      await signOut(auth);
      $("loginError").textContent = "Tài khoản chưa được cấp quyền admin.";
      return;
    }
    await openPage("overview");
  } catch (error) { notify(callableError(error)); }
});
