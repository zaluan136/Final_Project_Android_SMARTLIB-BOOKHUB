# SmartLib / BookHub

Ứng dụng Android và web quản lý đặt lịch mượn, trả sách thư viện. Nhóm thực hiện: Nguyễn Hòa Khang (524H0098), Lý Gia Luân (524H0109).

Android dùng Java + XML; web quản trị dùng Vite và JavaScript. Firebase Authentication quản lý đăng nhập, Cloud Firestore lưu sách và phiếu.

## Trạng thái và phạm vi

Dự án đang ở giai đoạn prototype, **chưa sẵn sàng phát hành**. App dùng dữ liệu Firebase online, không có lựa chọn chuyển sang chế độ offline trong luồng chính.

| Nội dung                                                                            | Trạng thái                                                                                                                                                  |
| ----------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Đăng nhập, đăng ký, xác minh email, quên mật khẩu                                   | Đã tích hợp Firebase Auth; cần kiểm thử cấu hình và các tài khoản thật.                                                                                     |
| Danh mục, tìm kiếm, lọc, chi tiết và vị trí kệ                                      | Có trong app; nguồn dữ liệu đọc từ Firestore.                                                                                                               |
| Đặt lịch, hủy, bàn giao, gia hạn, trả, phí quá hạn                                  | Có mã nghiệp vụ; cần kiểm thử toàn bộ trên Firebase và đồng thời với nhiều tài khoản. Phí chỉ được ghi nhận, không phải thanh toán.                         |
| Thêm sách trên Android                                                              | Có form và tìm ấn bản Google Books; chưa có Hardcover/Open Library trên app.                                                                                |
| Web quản trị                                                                        | Có quản lý sách, phiếu, tài khoản và quy định. Đọc sách/phiếu trực tiếp từ Firestore; thao tác quản trị dùng backend local. Danh sách web giới hạn 500 mục. |
| Metadata trên web                                                                   | Hỗ trợ Google Books, Open Library và Hardcover khi backend có token. Dữ liệu phụ thuộc từng nguồn, có thể thiếu trường.                                     |
| Hàng chờ online, quét QR/barcode/RFID, push, sơ đồ thư viện, ghi nhận sách hỏng/mất | Chưa hoàn chỉnh hoặc chưa triển khai; không trình bày như tính năng đã hoạt động.                                                                           |

**Chưa chuyển hoàn toàn sang Spark:** bản Android debug gửi thao tác ghi qua backend local; bản release vẫn gọi Cloud Functions. Firestore Rules hiện chặn ghi trực tiếp từ client. Không xóa Functions hoặc tắt backend trước khi có phương án thay thế đã kiểm thử. Xem [tài liệu Firebase](docs/FIREBASE.md).

## Chuẩn bị

- Windows, Android Studio, Android SDK 37, Gradle JDK 25; dự án cấu hình AGP 9.5.3 và Gradle Wrapper 9.6.0. Android hỗ trợ từ API 24.
- Node.js 22 và npm. Có Internet để truy cập Firebase và các nguồn dữ liệu sách.
- Đặt cấu hình Firebase Android phù hợp project vào `app/google-services.json`. Không đưa service-account key, token hoặc mật khẩu vào Git.
- Bật Email/Password trong Firebase Authentication; chuẩn bị Firestore và tài khoản đã xác minh email. Quyền admin/thủ thư được xác định bằng custom claim.

Mở PowerShell tại thư mục gốc, cài phụ thuộc:

```powershell
npm.cmd run setup
```

## Chạy web và backend local

Backend sử dụng Firebase Admin SDK và chỉ lắng nghe trên máy quản trị. Cấu hình Application Default Credentials hoặc service-account key có quyền phù hợp. Ví dụ dùng key ở ngoài project:

```powershell
$env:GOOGLE_CLOUD_PROJECT = "smartlib-bookhub"
$env:GOOGLE_APPLICATION_CREDENTIALS = "C:\\duong-dan-ngoai-project\\service-account.json"
$env:HARDCOVER_API_TOKEN = [System.Net.NetworkCredential]::new("", (Read-Host "Hardcover API token (có thể bỏ qua)" -AsSecureString)).Password
npm.cmd run backend
```

Giữ cửa sổ backend mở. Nếu không cấu hình token, các nguồn sách khác vẫn dùng được nhưng Hardcover không hoạt động. Không nhập token vào mã nguồn hoặc chia sẻ trong chat.

Mở PowerShell thứ hai tại thư mục gốc:

```powershell
npm.cmd run web
```

Mở [http://127.0.0.1:5173/](http://127.0.0.1:5173/) và đăng nhập bằng tài khoản admin hoặc thủ thư đã xác minh email. Backend mặc định chạy tại `127.0.0.1:4174`. Không triển khai server local này ra Internet như đang cấu hình.

## Chạy Android debug

1. Mở thư mục gốc bằng Android Studio, đồng bộ Gradle và chọn module `app`.
2. Kết nối thiết bị với ADB hoặc chạy emulator; giữ backend local hoạt động.
3. Chạy `adb reverse tcp:4174 tcp:4174` cho thiết bị. Nếu có nhiều thiết bị, dùng `adb -s SERIAL reverse tcp:4174 tcp:4174`.
4. Run app, đăng nhập tài khoản đã xác minh. Độc giả dùng mục Khám phá và Phiếu mượn; thủ thư/admin dùng mục Quản lý.

Khi kết nối ADB bị ngắt có thể cần chạy lại lệnh reverse. App debug không thể gửi thao tác ghi nếu không kết nối được backend local.

## Build và kiểm thử

Các lệnh dưới chạy tại thư mục gốc trên Windows:

```powershell
npm.cmd run build          # Web production + Android debug
npm.cmd run android:check  # Unit test Android + lintDebug
npm.cmd run test:backend   # Unit test Node
npm.cmd run test:rules     # Rules trên Firestore Emulator, project giả lập
```

Có thể chạy riêng `npm.cmd run web:build` hoặc `npm.cmd run android:build`. Lần đầu chạy kiểm thử Rules cần Firebase CLI, Java và tải Firestore Emulator. Kiểm thử thiết bị cần thiết bị/emulator đang chạy:

```powershell
.\\gradlew.bat :app:connectedDebugAndroidTest
```

APK debug nằm tại `app/build/outputs/apk/debug/`. `assembleRelease` chỉ kiểm tra build; dự án chưa cấu hình ký release hoàn chỉnh và bản release vẫn phụ thuộc Functions. Kiểm thử Rules hiện mới bao phủ quyền đọc và từ chối ghi trực tiếp; chưa bao phủ giao dịch trực tiếp hay tranh chấp tồn kho.

## Bước tiếp theo

1. Hoàn thiện giao dịch Firestore và Rules cho Spark; kiểm thử quyền và đặt đồng thời trước khi triển khai.
2. Kiểm thử thực tế toàn bộ luồng đặt, bàn giao, gia hạn, trả và quản trị bằng các vai trò khác nhau.
3. Xử lý bản release, App Check, ký ứng dụng và rà soát phụ thuộc. `npm audit` gần đây báo cảnh báo mức cao trong cây phụ thuộc web; cần đánh giá trước phát hành.
4. Cập nhật báo cáo theo các tính năng đã kiểm chứng; các tính năng chưa làm để ở phần hướng phát triển.
