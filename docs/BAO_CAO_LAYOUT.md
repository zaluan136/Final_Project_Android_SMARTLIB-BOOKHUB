# Báo cáo bố cục giao diện SmartLib / BookHub

## 1. Thông tin đề tài

- **Tên đề tài:** Ứng dụng đặt lịch mượn và quản lý trả sách.
- **Thành viên:** Nguyễn Hòa Khang (524H0098), Lý Gia Luân (524H0109).
- **Phạm vi tài liệu:** Mô tả bố cục giao diện Android và web quản lý theo mã nguồn hiện tại.
- **Công nghệ:** Android Views với Java và XML; web sử dụng HTML, CSS và JavaScript; Firebase Authentication và Cloud Firestore cung cấp xác thực và dữ liệu.

## 2. Mục tiêu thiết kế

Giao diện hỗ trợ độc giả tìm sách, đặt lịch mượn và theo dõi phiếu. Thủ thư xử lý phiếu và quản lý sách. Quản trị viên quản lý thêm tài khoản và quy định. Các chức năng được phân theo vai trò tài khoản.

Trên Android, thanh điều hướng dẫn đến bốn mục: **Khám phá**, **Phiếu mượn**, **Quản lý** và **Thư viện**. Nội dung chính dùng thẻ, danh sách cuộn và nút xác nhận. Bố cục có tài nguyên riêng cho màn hình rộng từ 600 dp.

## 3. Bố cục ứng dụng Android

### 3.1. Đăng nhập

- Nhận diện BookHub, tiêu đề và hướng dẫn đăng nhập.
- Trường email, mật khẩu; nút đăng nhập, tạo tài khoản độc giả và quên mật khẩu.
- Tài khoản cần xác minh email để sử dụng dữ liệu trực tuyến.
- **Minh họa đề xuất:** Chèn ảnh màn hình đăng nhập và chú thích các thành phần.

### 3.2. Khám phá

- Thanh tìm kiếm theo tên sách, tác giả hoặc ISBN.
- Bộ lọc thể loại, trạng thái còn sách và tùy chọn sắp xếp.
- Danh sách sách hiển thị bìa, thông tin cơ bản và vị trí kệ khi dữ liệu có sẵn.
- **Minh họa đề xuất:** Chèn ảnh danh mục và ảnh kết quả tìm kiếm.

### 3.3. Chi tiết và đặt lịch

- Hiển thị bìa, mô tả, thông tin xuất bản, số bản còn và thông tin mượn.
- Độc giả chọn ngày nhận và xác nhận đặt lịch. Kết quả phụ thuộc quy định, số bản sách và kết nối backend.
- **Minh họa đề xuất:** Chèn ảnh chi tiết sách và hộp thoại chọn ngày nhận.

### 3.4. Phiếu mượn

- Danh sách phiếu hiển thị trạng thái, ngày nhận hoặc hạn trả và thao tác phù hợp.
- Nhắc phiếu quá hạn và phiếu đến hạn trong ba ngày ngay trên màn hình.
- Độc giả có thể hủy hoặc gia hạn khi phiếu đủ điều kiện.
- **Minh họa đề xuất:** Chèn ảnh phiếu đang xử lý và phiếu đã trả.

### 3.5. Quản lý

- Khu vực dành cho thủ thư và quản trị viên; độc giả thấy thông báo giới hạn quyền.
- Tổng quan số bản sách, bản có sẵn, bản đang mượn và yêu cầu chờ.
- Nút thêm đầu sách và danh sách phiếu tại quầy; hỗ trợ duyệt, bàn giao và xác nhận trả theo trạng thái.
- **Minh họa đề xuất:** Chèn ảnh tổng quan và thao tác duyệt phiếu.

### 3.6. Thư viện

- Hiển thị thông tin thư viện, quy định mượn và nút đăng xuất.
- Các mục giới thiệu và vị trí kệ có thể mở rộng hoặc thu gọn.
- Phần sơ đồ kệ trong giao diện là nội dung minh họa, không xác nhận vị trí thực tế.
- **Minh họa đề xuất:** Chèn ảnh thông tin thư viện và quy định.

## 4. Bố cục web quản lý

- **Đăng nhập:** Email, mật khẩu và thông báo xác thực; dành cho thủ thư và quản trị viên.
- **Thanh điều hướng:** Dẫn đến các trang quản lý theo quyền của tài khoản.
- **Nội dung chính:** Các thẻ thống kê, biểu mẫu và bảng dữ liệu sách, phiếu và tài khoản.
- **Quản lý tài khoản:** Hiển thị vai trò, trạng thái, xác minh email, ngày tạo và UID; quản trị viên có thể thay đổi vai trò hoặc trạng thái theo quyền được cấp.
- **Minh họa đề xuất:** Chèn ảnh tổng quan, danh sách sách, phiếu và tài khoản. Che thông tin cá nhân và UID khi cần.

## 5. Tính nhất quán thuật ngữ

| Thuật ngữ | Cách dùng |
| --- | --- |
| Độc giả | Người tìm và đặt mượn sách. |
| Thủ thư | Nhân viên xử lý sách và phiếu. |
| Quản trị viên | Người có quyền quản trị hệ thống. |
| Đầu sách | Một mục sách trong danh mục. |
| Bản sách | Một bản vật lý thuộc đầu sách. |
| Phiếu mượn | Bản ghi yêu cầu và quá trình mượn, trả. |
| Ngày nhận | Ngày độc giả hẹn nhận sách. |
| Hạn trả | Ngày cần trả sách sau khi nhận. |
| Kệ | Vị trí lưu sách được ghi trong dữ liệu. |

## 6. Kiểm thử và giới hạn

- Build Android, unit test và lint đã từng chạy thành công; bộ kiểm thử thiết bị gần nhất đạt 10/10. Kết quả cần chạy lại nếu mã thay đổi trước khi nộp.
- Cần kiểm thử thực tế đầy đủ luồng đặt lịch, duyệt, nhận, trả và hết hạn; không coi unit test là bằng chứng đã kiểm tra toàn bộ luồng.
- Backend local và kết nối Firebase cần hoạt động để kiểm thử các thao tác ghi trên bản debug.
- Nhắc hạn hiện hiển thị trong ứng dụng, không phải thông báo đẩy. QR/barcode, sơ đồ thư viện thực tế và hàng chờ trực tuyến chưa hoàn chỉnh.
- Ảnh minh họa trong tài liệu này là vị trí cần bổ sung, không phải ảnh đã được thu thập.

## 7. Hướng dẫn bổ sung hình ảnh

Chụp màn hình từ bản chạy thực tế sau khi đã kiểm thử. Đặt tên hình theo thứ tự xuất hiện, ví dụ **Hình 3.1 — Màn hình đăng nhập**. Với mỗi hình, ghi ngắn gọn mục đích, thành phần chính và thao tác người dùng. Không đưa mật khẩu, khóa Firebase hoặc dữ liệu cá nhân vào ảnh.
