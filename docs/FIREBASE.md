# Kết nối Firebase cho BookHub

Project cấu hình đã nhận: `smartlib-bookhub`; Android package: `com.example.smartlibandbookhub`. File `app/google-services.json` được dùng cục bộ và không đưa vào Git. File này là cấu hình client, **không cấp quyền triển khai** Cloud Functions hay chỉnh Firestore Rules.

## Thiết lập trên Firebase Console

1. Authentication → Sign-in method → bật **Email/Password**. Bật chống dò email (email enumeration protection), đặt chính sách mật khẩu tối thiểu 12 ký tự phía Firebase. Kiểm tra mẫu email xác minh/đặt lại mật khẩu và ngôn ngữ phù hợp.
2. Tạo Cloud Firestore ở **production mode**. Chọn vùng phù hợp (ưu tiên Singapore khi phù hợp dữ liệu của bạn); vị trí database không đổi dễ dàng sau khi tạo.
3. Cloud Functions Gen 2 và lịch Cloud Scheduler cần project bật thanh toán **Blaze**. Xem giá và thiết lập cảnh báo ngân sách trước khi triển khai. Chưa có thao tác bật thanh toán hoặc triển khai từ phiên làm việc này.
4. App Check → đăng ký Android app. Bản release dùng **Play Integrity** với thông tin chứng thư SHA-256 và cấu hình phân phối phù hợp. Bản debug dùng Debug provider: đăng ký debug token hiển thị trong Logcat của máy phát triển vào Console; không gửi token lên Git hoặc chat.
5. Callable `bookhub` yêu cầu App Check. Các callable quản trị hiện kiểm tra Firebase Auth, email xác minh và custom claim role; chưa bật App Check cho web admin. Có thể bật enforcement Firestore sau khi kiểm tra app đã lấy token thành công. Không tắt Rules hoặc mở `allow read, write: if true` để xử lý lỗi.

## Triển khai từ máy của chủ project

Cần Node.js 22, Firebase CLI và quyền triển khai trên project. Dùng đăng nhập tương tác trên máy của bạn, không gửi access token/service-account key cho người khác.

```sh
npm install -g firebase-tools
firebase login
cd firebase
firebase use smartlib-bookhub
cd functions
npm ci
npm test
npm run check
cd ..
firebase deploy --only firestore:rules,firestore:indexes,functions --project smartlib-bookhub
```

Region Functions là `asia-southeast1`, khớp Android client. Chờ indexes hoàn thành. Rules chặn toàn bộ ghi trực tiếp từ app; không cho phép client tự cấp role, sửa tồn kho, ngày đến hạn hoặc phí.

## Khởi tạo admin và quản lý vai trò

Tài khoản chủ dự án có UID `edm47evBHnWIO4BgcU5sjrNL0323`. Xác minh email của tài khoản này rồi đăng nhập web. Nếu chưa có role admin, web hiện nút khởi tạo; callable `bootstrapInitialAdmin` chỉ cấp quyền cho UID này. Sau khi cấp role, đăng nhập lại.

Admin có thể mở mục **Tài khoản** trên web để tạo độc giả/thủ thư/admin, đổi role và khóa tài khoản. Tạo tài khoản dùng Firebase Authentication; role được gán bằng callable Admin SDK, còn tài khoản mới nhận email xác minh. Không cần Application Default Credentials, Google Cloud CLI hay service-account key trên máy chạy web.

Danh mục mẫu có thể được tạo từ web sau khi đăng nhập admin. Công cụ `firebase/functions/tools/admin.js` vẫn là công cụ tùy chọn dành cho máy vận hành tin cậy; không dùng key của nó trong app/web hoặc Git. Role mặc định là `reader`; role hợp lệ là `reader`, `librarian` và `admin`. Người dùng cần đăng nhập lại sau khi đổi role để lấy custom claim mới.

## Kiểm thử bắt buộc trước khi dùng thật

- Hai độc giả tranh bản sách cuối cùng: chỉ một giao dịch thành công; tồn kho không âm.
- Hai thiết bị cùng một độc giả đặt cùng sách: chỉ một phiếu active.
- Độc giả không đọc phiếu người khác, không tự sửa role/stock/dueDay bằng SDK hay REST.
- Token chưa xác minh email và App Check thiếu/không hợp lệ phải bị từ chối.
- Mất mạng sau khi gửi thao tác: nút “Thử lại” dùng cùng request ID, không bàn giao/trả/giữ sách lần hai.
- Thử cấp/hạ quyền, mượn quá hạn, phí sát ranh giới ngày UTC+7 và job hết hạn.
- Không gọi staging là production trước khi test Rules và transaction bằng Firestore emulator hoặc project thử nghiệm.

Các test Node hiện kiểm tra policy thuần, **chưa kiểm tra các giao dịch hoặc Rules trên Firestore**. Chưa xác nhận backend đã triển khai hay Auth/App Check đã bật trên Console. Không dùng dữ liệu cá nhân thật trước khi hoàn thành các bước này.

## Phạm vi online hiện tại

App hỗ trợ đăng nhập/đăng ký/xác minh/khôi phục mật khẩu, đọc danh mục/phiếu, đặt ngày hẹn trong 7 ngày, bàn giao, hủy, gia hạn và trả sách. Admin và thủ thư dùng app cho nghiệp vụ thư viện; web cho phép hai role này quản lý sách, bàn giao/trả và theo dõi phiếu. Admin có thêm quản lý tài khoản và quy định. Web gọi callable Functions trực tiếp, không phụ thuộc API cục bộ hoặc ADC.

Cloud Functions và Rules trong source chưa được triển khai từ phiên làm việc này. Khi chạy web với Firebase thật, phải triển khai backend trước. Danh mục web tải tối đa 500 sách/phiếu; app tải tối đa 100. Hàng chờ online, thông báo đẩy, QR/barcode/RFID, sơ đồ thư viện, phạt hư hỏng/mất và phân trang chưa triển khai. Dữ liệu offline demo và tài khoản online độc lập nhau.
