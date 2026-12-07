# Firebase và backend SmartLib

Cấu hình dự án hiện dùng Firebase project `smartlib-bookhub` và package Android `com.example.smartlibandbookhub`. Cấu hình client `app/google-services.json` không thay thế thông tin xác thực quản trị.

## Kiến trúc hiện tại

- Firebase Authentication xác thực email/mật khẩu; role được lấy từ custom claim `reader`, `librarian` hoặc `admin`.
- Firestore lưu danh mục, phiếu và quy định. Rules trong repository cho phép đọc theo quyền và từ chối client ghi trực tiếp.
- Android debug và các thao tác ghi/quản trị web gọi backend local ở `127.0.0.1:4174`; backend dùng Admin SDK và kiểm tra danh tính, role và nghiệp vụ.
- Android release gọi callable Cloud Functions tại `asia-southeast1`. Tác vụ hết hạn theo lịch trong source chỉ hoạt động nếu Functions/Scheduler được cấu hình và triển khai.
- Web tìm Hardcover qua backend để giữ token ở máy chủ. Google Books và Open Library là các nguồn khác; không có gì đảm bảo mỗi sách đủ metadata.

## Thiết lập

1. Đăng ký app Android đúng package và đặt `google-services.json` tương ứng vào `app/`.
2. Bật Email/Password trong Firebase Authentication; kiểm tra email xác minh và cấu hình Firestore của project.
3. Dùng tài khoản admin/thủ thư đã được cấp custom claim để vào web. Admin SDK cần thông tin xác thực hợp lệ; tài khoản web không tự cấp cho chính nó quyền admin.
4. App Check Android release sử dụng Play Integrity; cần cấu hình Firebase và chứng thư phù hợp trước khi kiểm thử bản release. Không đưa debug token lên Git hoặc chat.

Chạy local theo [README](../README.md#chạy-web-và-backend-local). Script `npm start` yêu cầu đường dẫn service account hoặc biến `GOOGLE_APPLICATION_CREDENTIALS`; cấu hình Firebase client không cấp quyền Admin SDK. Chỉ gửi key riêng cho người được giao kiểm thử, không đưa key vào APK, web hoặc Git.

## Chạy kiểm thử

Tại thư mục gốc trên Windows:

```powershell
npm.cmd run setup
npm.cmd run test:backend
npm.cmd run test:rules
npm.cmd run android:check
```
