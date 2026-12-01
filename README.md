# BookHub / SmartLib — Java + XML

Ứng dụng Android quản lý đặt lịch mượn và trả sách. Phát triển từ project Android Studio trên nhánh `main`; giữ package `com.example.smartlibandbookhub` và toolchain của dự án.

## Trạng thái thực tế

Đây là **prototype đa nền tảng Android và web, dùng Firebase làm nguồn dữ liệu online chung**. Backend local phục vụ web và app debug, dùng Firebase Authentication và Firestore online. Cần kiểm thử các luồng trên thiết bị với dữ liệu thật.

| Chức năng | Ngoại tuyến | Firebase |
|---|---|---|
| Danh mục, tìm tên/tác giả/ISBN không dấu, lọc thể loại | Có | Đọc tối đa 100 đầu sách, chưa tìm kiếm/phân trang |
| Đặt ngày nhận trong 7 ngày, chặn trùng, giới hạn phiếu | Có | Có chọn ngày; API kiểm tra ngày, cần kiểm thử trên project thật |
| Hàng chờ FIFO và tự chuyển khi có sách | Có | Chưa triển khai; từ chối khi hết bản |
| Thủ thư bàn giao, nhận trả; độc giả gia hạn/hủy | Có | Đã viết client + callable functions; chưa xác nhận trên project thật |
| Phí quá hạn, snapshot ngày trả/đơn giá | Có | Đã viết kiểm tra phía máy chủ; phí ghi nhận, không phải đã thu |
| Thêm/sửa/lưu trữ sách, quy định mượn | Có | Web dùng backend local; Android debug dùng backend local cho thao tác nghiệp vụ |
| Đăng ký, xác minh email, đăng nhập, quên mật khẩu | Không; chỉ đổi vai trò demo | Đã tích hợp SDK, cần bật Auth và cấu hình project |
| Phân quyền và giao dịch tồn kho trên server | Không có bảo vệ đa người dùng | Có mã Functions + Rules; chưa kiểm thử tích hợp Firestore |
| Quét camera QR/barcode, RFID, push notifications | Chưa có | Chưa có |
| Web quản lý sách, mượn trả và tài khoản | Không áp dụng | Web gọi backend local; admin quản lý tài khoản/quy định, admin và thủ thư quản lý sách/phiếu |

App Android viết bằng Java + XML; web admin dùng JavaScript/Vite. Firebase Authentication xác thực tài khoản, Firestore lưu danh mục và phiếu, Cloud Functions kiểm tra quyền và cập nhật nghiệp vụ. App có thể đăng nhập với admin, thủ thư hoặc độc giả; web dành cho admin và thủ thư. Bìa sách dùng URL HTTPS; chưa có sơ đồ vị trí hay thông báo nền.

## Vai trò và quyền

| Vai trò | Android app | Web |
|---|---|---|
| Admin | Xem danh mục, theo dõi phiếu và xử lý nghiệp vụ thư viện | Quản lý tài khoản/vai trò, quy định; quản lý sách, mượn trả |
| Thủ thư | Quản lý sách, xác nhận bàn giao và trả sách | Quản lý sách, xác nhận bàn giao và trả sách |
| Độc giả | Tìm sách, đặt lịch, xem phiếu của mình, hủy hoặc gia hạn khi đủ điều kiện | Không có quyền vào trang quản trị |

Thao tác thay đổi dữ liệu trong bản debug dùng backend local, áp dụng cùng nghiệp vụ Functions; Firestore Rules bảo vệ các thao tác client. Web chỉ tạo sách, chỉnh sửa và lưu trữ/khôi phục; không xóa cứng sách để giữ lịch sử phiếu. Độc giả chỉ đọc phiếu của chính mình. Role lấy từ Firebase custom claims, không lấy từ lựa chọn trong giao diện.

Form thêm sách trong chế độ demo offline có thể chọn metadata mẫu. Form quản lý sách trên web hỗ trợ tra Google Books/Open Library và cho phép kiểm tra/chỉnh lại trước khi lưu.

## Chạy backend local và web

Firebase Authentication và Firestore vẫn dùng online. Backend chạy trên máy quản trị, dùng service account và chỉ lắng nghe trên máy đó.

Mở PowerShell thứ nhất tại thư mục project (thay đường dẫn key bằng file thực tế):

```powershell
$env:GOOGLE_CLOUD_PROJECT="smartlib-bookhub"
$env:HARDCOVER_API_TOKEN = [System.Net.NetworkCredential]::new("", (Read-Host "Hardcover API token" -AsSecureString)).Password
$env:GOOGLE_APPLICATION_CREDENTIALS="C:\Users\Luan\Downloads\smartlib-bookhub-firebase-adminsdk-fbsvc-c64819498d.json"
cd firebase\functions
npm.cmd install
node local-admin-server.js
```

Giữ cửa sổ này mở. Mở PowerShell thứ hai tại thư mục project:

```powershell
npm.cmd --prefix web-admin/SmartLib install
npm.cmd run web
```

Mở http://localhost:5173. Với app Android debug, kết nối điện thoại qua USB và bật USB debugging, hoặc khởi động máy ảo; chạy `adb reverse tcp:4174 tcp:4174` cho từng thiết bị trước khi chạy app. Nếu có nhiều thiết bị, dùng `adb -s SERIAL reverse tcp:4174 tcp:4174`. App debug gọi backend local qua kết nối này. Bản release vẫn yêu cầu Cloud Functions. Giữ service account key bên ngoài repository, không chia sẻ key.

## Mở bằng Android Studio

1. Mở thư mục chứa `settings.gradle.kts`, không mở thư mục gitlink lồng bên trong.
2. Dùng Android Studio hỗ trợ AGP **9.5.3**, Gradle **9.6.0**, Gradle JDK **25**, SDK **37.0**. `minSdk = 24`; Java source/target 11 theo project gốc.
3. Sync Gradle rồi Run module `app`. Gradle dùng Kotlin DSL nhưng ứng dụng viết bằng Java + XML.
4. `app/google-services.json` là file cấu hình Firebase cục bộ, được Git ignore. Nếu chưa có file, demo vẫn build/chạy; màn hình Firebase sẽ hướng dẫn cấu hình.
5. Với Firebase, xem [hướng dẫn đầy đủ](docs/FIREBASE.md). Không đưa service-account key vào APK/repository.

## Chạy demo

- **Khám phá** → chọn sách → chọn ngày nhận → **Phiếu mượn**.
- Chuyển vai trò demo **Thủ thư** → **Quản lý** → xác nhận bàn giao.
- Chuyển **Độc giả** → gia hạn; đổi về **Thủ thư** để nhận trả.
- **Quản trị** → **Thư viện** → điều chỉnh quy định.
- Sửa/ẩn sách bằng cách mở chi tiết sách khi đang ở vai trò thủ thư/quản trị. Tại **Quản lý → Thêm đầu sách**, có thể chọn dữ liệu mẫu rồi nhập vị trí và số bản.
- **Thư viện → Kết nối thư viện Firebase** mở chế độ online. Admin và thủ thư có thể quản lý sách và phiếu theo quyền; admin có thêm quản lý tài khoản và quy định. Web local cần dùng Firebase callable functions, không cần cài service-account key/API Admin cục bộ.

Ngày demo dựa trên lịch thiết bị; ngày Firebase tính trên máy chủ theo `Asia/Ho_Chi_Minh` (UTC+7). Phiếu online hết hạn được xử lý theo lịch 30 phút, mỗi lượt tối đa 200 phiếu. Gia hạn online hiện chưa có kiểm tra hàng chờ vì tính năng hàng chờ online chưa triển khai.

## Kiểm tra

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
# Cần thiết bị hoặc emulator đang chạy; bộ test lưu trữ/giao diện dùng API 26+.
./gradlew :app:connectedDebugAndroidTest
cd firebase/functions
npm ci
npm test
npm run check
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. Báo cáo Gradle nằm trong `app/build/reports/`.
Các test Java kiểm tra nghiệp vụ độc lập; test Android kiểm tra khởi động/điều hướng/lưu dữ liệu; test Node kiểm tra policy Firebase. Test Node không thay thế kiểm thử Firestore Rules, giao dịch đồng thời và App Check trên emulator/staging.

## Cấu trúc

- `domain/Library.java`: quy tắc demo, không phụ thuộc Android.
- `data/LibraryStore.java`: JSON có phiên bản, ghi nguyên tử bằng `AtomicFile`; lỗi đọc không tự xóa dữ liệu.
- `MainActivity.java`, các `Fragment`, `LibraryViewModel.java` và `res/layout/`: điều hướng, trạng thái và giao diện demo; I/O chạy trên executor riêng.
- `BookPicker.java`: tìm và chọn sách từ nguồn mẫu; chưa kết nối API metadata.
- `FirebaseActivity.java`: đăng nhập và nghiệp vụ online cho admin, thủ thư, độc giả; quyền được đọc từ Firebase custom claims.
- `firebase/functions/`: kiểm tra role, quản lý tài khoản/sách/quy định, giao dịch mượn trả, khóa chống đặt trùng và receipt chống lặp yêu cầu.
- `firebase/firestore.rules`: client chỉ đọc theo quyền, mọi ghi bị từ chối; Functions dùng Admin SDK.

Tên lớp Java dùng PascalCase, tên phương thức và biến dùng camelCase; tài nguyên Android dùng snake_case. Các layout `activity_main.xml` có phiên bản theo chiều rộng để đổi giữa thanh điều hướng dưới và thanh bên; phần nội dung còn lặp giữa các phiên bản nên khi sửa giao diện cần kiểm tra cả điện thoại lẫn màn hình lớn. Một số chuỗi vẫn nằm trong Java và cần chuyển dần vào `strings.xml` khi chỉnh từng màn hình.

## Giới hạn an toàn và bước tiếp theo

Demo lưu dữ liệu cục bộ không mã hóa bổ sung, tắt Android backup; không dùng tài khoản hoặc dữ liệu cá nhân thật. Chọn vai trò demo không phải xác thực. Các trường công khai của mô hình demo chỉ phục vụ nội bộ, không phải ranh giới bảo mật.

Chưa triển khai: hàng chờ online, quét QR/barcode/RFID, thông báo đẩy, sơ đồ thư viện và ghi nhận sách hư hỏng/mất. Danh sách sách và phiếu trên web hiện giới hạn 500 mục; app tải tối đa 100 sách/100 phiếu mỗi lần. Trước khi dùng dữ liệu thật cần triển khai Functions/Rules/indexes và kiểm tra phân quyền, giao dịch đồng thời, retry, App Check, giao diện trên nhiều kích thước màn hình. Các mục chưa triển khai nên được ghi là phạm vi phát triển tiếp theo trong báo cáo.
