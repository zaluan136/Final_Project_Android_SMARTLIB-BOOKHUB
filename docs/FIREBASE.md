# Firebase và backend SmartLib

Cấu hình dự án hiện dùng Firebase project `smartlib-bookhub` và package Android `com.example.smartlibandbookhub`. Cấu hình client `app/google-services.json` không thay thế thông tin xác thực quản trị. Không đưa service-account key, token hoặc mật khẩu vào repository.

## Kiến trúc hiện tại

- Firebase Authentication xác thực email/mật khẩu; role được lấy từ custom claim `reader`, `librarian` hoặc `admin`.
- Firestore lưu danh mục, phiếu và quy định. Rules trong repository cho phép đọc theo quyền và từ chối client ghi trực tiếp.
- Android debug và các thao tác ghi/quản trị web gọi backend local ở `127.0.0.1:4174`; backend dùng Admin SDK và kiểm tra danh tính, role và nghiệp vụ.
- Android release gọi callable Cloud Functions tại `asia-southeast1`. Tác vụ hết hạn theo lịch trong source chỉ hoạt động nếu Functions/Scheduler được cấu hình và triển khai.
- Web tìm Hardcover qua backend để giữ token ở máy chủ. Google Books và Open Library là các nguồn khác; không có gì đảm bảo mỗi sách đủ metadata.

**Việc chuyển sang Spark không dùng Cloud Functions chưa hoàn tất.** Chưa được gỡ Functions hoặc cho client ghi trực tiếp trước khi có giao dịch, Rules và kiểm thử phù hợp. Không mở toàn bộ quyền Firestore để khắc phục lỗi.

## Thiết lập

1. Đăng ký app Android đúng package và đặt `google-services.json` tương ứng vào `app/`.
2. Bật Email/Password trong Firebase Authentication; kiểm tra email xác minh và cấu hình Firestore của project.
3. Dùng tài khoản admin/thủ thư đã được cấp custom claim để vào web. Admin SDK cần thông tin xác thực hợp lệ; tài khoản web không tự cấp cho chính nó quyền admin.
4. App Check Android release sử dụng Play Integrity; cần cấu hình Firebase và chứng thư phù hợp trước khi kiểm thử bản release. Không đưa debug token lên Git hoặc chat.

Chạy local theo [README](../README.md#chạy-web-và-backend-local). Backend cần Application Default Credentials hoặc `GOOGLE_APPLICATION_CREDENTIALS`; cấu hình Firebase client không cấp quyền Admin SDK. Không chia sẻ key hoặc dùng key trong APK/web.

## Chạy kiểm thử

Tại thư mục gốc trên Windows:

```powershell
npm.cmd run setup
npm.cmd run test:backend
npm.cmd run test:rules
npm.cmd run android:check
```

Kiểm thử Rules dùng project giả lập `demo-smartlib-security`, không thay đổi dữ liệu thật. Các bài test hiện xác nhận quyền đọc và chặn ghi trực tiếp; chưa chứng minh giao dịch mượn trả, tính nhất quán kho hoặc xử lý đồng thời. Test Node kiểm tra policy riêng, không thay thế kiểm thử Firebase end-to-end.

Trước release cần kiểm tra ít nhất: hai người cùng đặt bản cuối; một người đặt trùng; tài khoản sai vai trò; hủy, bàn giao, gia hạn và trả; phí và ranh giới ngày Việt Nam; lỗi mạng/thử lại; App Check và kiểm thử trên thiết bị có dữ liệu thử nghiệm.

## Triển khai và giới hạn

Không mặc định triển khai Rules, indexes hoặc Functions chỉ vì build/test thành công. So sánh cấu hình với project đích và kiểm thử trước khi triển khai. Nếu tiếp tục dùng Functions, cần xác nhận trạng thái dịch vụ và yêu cầu thanh toán của project; trong kiến trúc hiện tại không thể khẳng định bản release hoạt động chỉ với Spark.

Không có job tự động hết hạn khi chỉ chạy backend local. Hàng chờ online, thông báo đẩy, QR/barcode/RFID, sơ đồ thư viện và xử lý sách hỏng/mất chưa hoàn chỉnh. Nội dung này thuộc hướng phát triển, không mô tả là đã hoạt động.
