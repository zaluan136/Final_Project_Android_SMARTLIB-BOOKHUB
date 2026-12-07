# SmartLib / BookHub

Ứng dụng Android và web quản lý đặt lịch mượn, trả sách thư viện. Nhóm thực hiện: Nguyễn Hòa Khang (524H0098), Lý Gia Luân (524H0109).

Android dùng Java + XML; web quản trị dùng Vite và JavaScript. Firebase Authentication quản lý đăng nhập, Cloud Firestore lưu sách và phiếu.

## Tài khoản kiểm thử

Các tài khoản sau đang hoạt động và đã xác minh email theo Firebase tại thời điểm kiểm tra.

| Vai trò | Tài khoản | Mật khẩu |
| --- | --- | --- |
| Độc giả | `user1@gmail.com` | Nhóm cung cấp riêng |
| Thủ thư | `thuthu-demo-81de4801@example.com` | Nhóm cung cấp riêng |
| Quản trị viên | `admin@gmail.com` | Nhóm cung cấp riêng |

Firebase Authentication không cho phép xem lại mật khẩu hiện tại. Nhóm cần cung cấp mật khẩu đang dùng hoặc thiết lập tài khoản kiểm thử trước khi nộp. Web quản trị dành cho thủ thư và quản trị viên.

Để kiểm tra, độc giả tìm sách và đặt lịch. Thủ thư duyệt phiếu, bàn giao và nhận trả. Quản trị viên có thể quản lý tài khoản và quy định trên web. Theo cấu hình mặc định trong mã nguồn, mỗi độc giả có tối đa 3 phiếu đang xử lý, thời hạn mượn 14 ngày, được gia hạn 1 lần thêm 7 ngày và phí quá hạn là 3.000 đồng mỗi ngày. Quản trị viên có thể cập nhật quy định.

## Trạng thái và phạm vi

Dự án đang ở giai đoạn prototype, **chưa sẵn sàng phát hành**. App dùng dữ liệu Firebase online, không có lựa chọn chuyển sang chế độ offline trong luồng chính.

| Nội dung                                                                            | Trạng thái                                                                                                                                                  |
| ----------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Đăng nhập, đăng ký, xác minh email, quên mật khẩu                                   | Đã tích hợp Firebase Auth; cần kiểm thử cấu hình và các tài khoản thật.                                                                                     |
| Danh mục, tìm kiếm, lọc, chi tiết và vị trí kệ                                      | Có trong app; nguồn dữ liệu đọc từ Firestore.                                                                                                               |
| Đặt lịch, hủy, bàn giao, gia hạn, trả, phí quá hạn                                  | Có mã nghiệp vụ; cần kiểm thử toàn bộ trên Firebase và đồng thời với nhiều tài khoản. Phí chỉ được ghi nhận, không phải thanh toán.                         |
| Thêm sách trên Android                                                              | Có form và tìm ấn bản Google Books; chưa có Hardcover/Open Library trên app.                                                                                |
| Nhắc hạn trả                                                                        | Mục Phiếu mượn hiển thị sách quá hạn và đến hạn trong 3 ngày; không gửi thông báo đẩy.                                                                      |
| Web quản trị                                                                        | Có quản lý sách, phiếu, tài khoản và quy định. Đọc sách/phiếu trực tiếp từ Firestore; thao tác quản trị dùng backend local. Danh sách web giới hạn 500 mục. |
| Metadata trên web                                                                   | Hỗ trợ Google Books, Open Library và Hardcover khi backend có token. Dữ liệu phụ thuộc từng nguồn, có thể thiếu trường.                                     |
| Hàng chờ online, quét QR/barcode/RFID, push, sơ đồ thư viện, ghi nhận sách hỏng/mất | Chưa hoàn chỉnh hoặc chưa triển khai; không trình bày như tính năng đã hoạt động.                                                                           |

**Chưa chuyển hoàn toàn sang Spark:** bản Android debug gửi thao tác ghi qua backend local; bản release vẫn gọi Cloud Functions. Firestore Rules hiện chặn ghi trực tiếp từ client. Không xóa Functions hoặc tắt backend trước khi có phương án thay thế đã kiểm thử. Xem [tài liệu Firebase](docs/FIREBASE.md).

## Chuẩn bị

- Windows hoặc macOS, Android Studio, Android SDK 37, Gradle JDK 25; dự án cấu hình AGP 9.5.3 và Gradle Wrapper 9.6.0. Android hỗ trợ từ API 24.
- Node.js 22 và npm. Có Internet để truy cập Firebase và các nguồn dữ liệu sách.
- Đặt cấu hình Firebase Android phù hợp project vào `app/google-services.json`. Không đưa service-account key, token hoặc mật khẩu vào Git.
- Bật Email/Password trong Firebase Authentication; chuẩn bị Firestore và tài khoản đã xác minh email. Quyền admin/thủ thư được xác định bằng custom claim.

## Chạy web và backend local

Clone repository hoặc giải nén ZIP mã nguồn. Kết nối Android qua ADB nếu cần dùng app. Mở terminal tại thư mục gốc và chạy:

- Windows PowerShell: `npm.cmd start`
- macOS: `npm start`

Script tự cài phụ thuộc từ các tệp khóa npm nếu còn thiếu. Người chấm cần nhận riêng cấu hình Firebase Android (`app/google-services.json`) để chạy app và đường dẫn tới thông tin xác thực Firebase dành cho backend. Cần tài khoản demo đã xác minh để đăng nhập.

Script chạy trên Windows và macOS. Lần đầu, nhập đường dẫn service account JSON có quyền với project. Script cấu hình ADB, chạy backend cùng web và hiển thị địa chỉ [http://127.0.0.1:5173/](http://127.0.0.1:5173/). Giữ terminal mở; nhấn Ctrl+C để dừng. Nếu cổng 4174 hoặc 5173 đã dùng, dừng tiến trình đang chiếm cổng trước.

Đăng nhập web bằng tài khoản admin hoặc thủ thư đã xác minh email. Backend dùng Firebase Admin SDK và chỉ lắng nghe trên máy quản trị tại `127.0.0.1:4174`. Không triển khai server local ra Internet. Nếu cần Hardcover, đặt biến môi trường `HARDCOVER_API_TOKEN` trước khi chạy script; không đưa token hoặc key vào Git hay chat.

## Chạy Android debug

1. Mở thư mục gốc bằng Android Studio, đồng bộ Gradle và chọn module `app`.
2. Kết nối thiết bị qua ADB hoặc chạy emulator.
3. Chạy `npm start` tại thư mục gốc và giữ terminal mở.

   Script lưu đường dẫn key tại `%LOCALAPPDATA%\SmartLib\credentials-path.txt` trên Windows hoặc `~/.config/smartlib/credentials-path.txt` trên macOS.
4. Run app và đăng nhập tài khoản đã xác minh. Độc giả dùng mục Khám phá và Phiếu mượn; thủ thư/admin dùng mục Quản lý.

Nếu thiết bị kết nối sau khi chạy script hoặc ADB bị ngắt, nhấn Ctrl+C rồi chạy lại. App debug không thể gửi thao tác ghi nếu không kết nối được backend local. Để đổi file service account, xóa file lưu đường dẫn hoặc đặt biến môi trường `GOOGLE_APPLICATION_CREDENTIALS` trước khi chạy.

## Build và kiểm thử

Các lệnh Android chạy tại thư mục gốc.

Windows (PowerShell):

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug
```

macOS (Terminal):

```sh
chmod +x gradlew
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest :app:lintDebug
```

Các lệnh tổng hợp khác:

```powershell
npm.cmd run build          # Web production + Android debug
npm.cmd run android:check  # Unit test Android + lintDebug
npm.cmd run test:backend   # Unit test Node
npm.cmd run test:rules     # Rules trên Firestore Emulator, project giả lập
```

Có thể chạy riêng `npm.cmd run web:build` hoặc `npm.cmd run android:build`. Lần đầu chạy kiểm thử Rules cần Firebase CLI, Java và tải Firestore Emulator. Kiểm thử thiết bị cần thiết bị/emulator đang chạy:

Trên macOS, dùng `npm run build`, `npm run android:check`, `npm run test:backend` và `npm run test:rules` cho các lệnh tương ứng.

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest
```

APK debug nằm tại `app/build/outputs/apk/debug/`. `assembleRelease` chỉ kiểm tra build; dự án chưa cấu hình ký release hoàn chỉnh và bản release vẫn phụ thuộc Functions. Kiểm thử Rules hiện mới bao phủ quyền đọc và từ chối ghi trực tiếp; chưa bao phủ giao dịch trực tiếp hay tranh chấp tồn kho.

## Bước tiếp theo

1. Hoàn thiện giao dịch Firestore và Rules cho Spark; kiểm thử quyền và đặt đồng thời trước khi triển khai.
2. Kiểm thử thực tế toàn bộ luồng đặt, bàn giao, gia hạn, trả và quản trị bằng các vai trò khác nhau.
3. Xử lý bản release, App Check, ký ứng dụng và rà soát phụ thuộc. `npm audit` gần đây báo cảnh báo mức cao trong cây phụ thuộc web; cần đánh giá trước phát hành.
4. Cập nhật báo cáo theo các tính năng đã kiểm chứng; các tính năng chưa làm để ở phần hướng phát triển.
