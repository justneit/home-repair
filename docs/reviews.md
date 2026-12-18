# Đánh giá dịch vụ và uy tín thợ

## Khách hàng

Mở lịch trên trang chi tiết yêu cầu để đánh giá hoặc vào `/customer/reviews` để xem lại và sửa.
Mỗi lịch có tối đa một đánh giá của chính chủ lịch. Điểm nguyên từ 1 đến 5 là bắt buộc.
Bỏ qua đánh giá không tạo điểm.

- Chỉ nhận lịch `COMPLETED` có sự kiện xác nhận thanh toán `PAYMENT_COMPLETED` và trạng thái
  `PAID`, hoặc được miễn phí qua `PAYMENT_WAIVED` hay `DISPUTE_RESOLVED` với
  `NOT_REQUIRED` và không còn tiền phải trả. Lịch hủy, dừng và tranh chấp chưa giải quyết không đủ điều kiện.
- Hạn gửi là 30 × 24 giờ từ sự kiện chuyển sang hoàn thành, tính theo UTC. Sau 24 giờ, tác vụ
  mỗi giờ chọn tối đa 200 lịch còn đủ điều kiện chưa được đánh giá để nhắc một lần.
- Cho sửa đánh giá chưa bị ẩn trong 7 × 24 giờ từ lần gửi đầu, kể cả khi hạn gửi mới đã hết.
  Hoàn tiền sau đó không xóa đánh giá. Hệ thống lưu các phiên bản trước trong nhật ký.
- Có thể thêm nhận xét tối đa 1.500 ký tự, sáu nhãn tích cực và tối đa bốn ảnh JPEG/PNG.
  Giới hạn mặc định 5 MB mỗi ảnh. Máy chủ kiểm tra định dạng và kích thước, giải mã và ghi lại
  dưới dạng PNG tối đa 1.280 px mỗi chiều, loại bỏ siêu dữ liệu. Khi sửa, giữ nguyên ảnh nếu
  không yêu cầu xóa hoặc chọn bộ ảnh thay thế. Ảnh phiên bản cũ không có đường dẫn công khai.
- Không đưa địa chỉ, liên hệ, chứng từ hay dữ liệu cá nhân vào nhận xét hoặc ảnh.
  Bộ lọc chặn một số mẫu số điện thoại và email. Kiểm duyệt viên cần xem xét thông tin
  trong hình ảnh hoặc nội dung viết cách điệu khi có báo cáo.

## Hồ sơ và thống kê

Chỉ hồ sơ đã duyệt của tài khoản đang hoạt động mới được công khai. Xác minh độc lập với điểm.
Tên khách công khai chỉ giữ ký tự đầu. API công khai không trả mã lịch, mã khách, liên hệ,
địa chỉ, chi tiết tài chính hoặc lịch sử kiểm duyệt.

- Điểm trung bình là tổng điểm chia cho số đánh giá đang hiển thị, làm tròn hai chữ số.
  Không có đánh giá thì điểm là `null` và giao diện ghi “Chưa có đánh giá”.
  Phân bố đếm từng mức 1–5. Ba nhãn phổ biến nhất lấy từ đánh giá 4–5 sao, đồng hạng xếp theo mã.
  Bộ lọc danh sách không thay đổi tổng hợp. Mỗi lần đọc tính lại từ dữ liệu hiện hành.
- Số lịch hoàn thành là số lịch `COMPLETED`, kể cả lịch miễn phí hoặc không được đánh giá.
  Tỷ lệ hoàn thành bằng số này chia cho tổng số lịch hoàn thành cộng số lịch hủy do
  `WORKER_CANCELLED` hoặc `WORKER_NO_SHOW`, nhân 100 và làm tròn một chữ số.
  Không tính lịch đang xử lý, dừng, hủy do khách, nền tảng hay chưa xác định trách nhiệm.
  Mẫu số bằng 0 thì không hiển thị tỷ lệ.

## Phản hồi và kiểm duyệt

Thợ đã duyệt vào `/worker/reviews` để lọc đánh giá và đăng, sửa hoặc xóa phản hồi công khai
tối đa 1.000 ký tự. Mỗi đánh giá có một ô phản hồi, không hỗ trợ hội thoại nhiều cấp.
Thông báo trong ứng dụng dùng khóa sự kiện duy nhất cho đánh giá mới, phản hồi đầu tiên,
lời nhắc và từng quyết định kiểm duyệt.

Khách hoặc thợ chọn **Báo cáo** dưới nội dung của người khác và nêu lý do.
Mỗi người chỉ có một báo cáo mở cho từng đối tượng. Tại `/admin/reviews`, chọn
**Có báo cáo chờ xử lý**, xem lịch sử và đối chiếu nội dung. Có thể lọc theo mã thợ,
ngày đăng theo giờ Việt Nam, điểm và trạng thái, hoặc tìm tên thợ, nhận xét và phản hồi.

Giữ nguyên ý kiến tiêu cực hợp lệ. Chỉ ẩn vi phạm như tiết lộ thông tin riêng tư, quấy rối
hoặc spam. Ghi lý do cho mỗi thao tác ẩn, khôi phục hoặc bác báo cáo. Quyết định đóng các
báo cáo mở của đúng đối tượng và được lưu cùng người thực hiện, thời điểm và bản chụp nội dung.
Ẩn phản hồi không đổi điểm. Ẩn đánh giá loại cả ảnh và phản hồi khỏi hồ sơ và loại điểm khỏi
thống kê. Khôi phục đánh giá vẫn tôn trọng trạng thái ẩn riêng của phản hồi.
Quản trị viên không được sửa điểm hay viết lại nhận xét.

## API và lưu trữ

Đường dẫn dưới `/api/v1`. Danh sách đánh giá dùng `page` từ 0, 10 mục mỗi trang và cờ `more`.
Các thao tác trên nội dung hiện có gửi lại `revision` để tránh ghi đè. Khi nhận 409, tải lại
dữ liệu trước khi thử lại. Giao dịch gửi khóa lịch và ràng buộc duy nhất trên `booking_id` ngăn gửi trùng.

| Phương thức | Đường dẫn | Chức năng |
| --- | --- | --- |
| GET | `/workers`, `/workers/{id}/reputation`, `/workers/{id}/reviews` | Danh sách thợ, tổng hợp, đánh giá công khai |
| GET | `/workers/{id}/reviews/photos/{photo}` | Ảnh hiện hành của đánh giá công khai |
| GET, POST, PUT | `/customer/bookings/{id}/review` | Điều kiện và đánh giá, gửi hoặc sửa bằng multipart với phần JSON `draft` và các phần `photos` |
| GET | `/{customer,worker,admin}/reviews` | Lịch sử cá nhân, đánh giá nhận được hoặc kiểm duyệt theo vai trò |
| POST, PUT, DELETE | `/worker/reviews/{id}/response` | Quản lý phản hồi của chính thợ |
| POST | `/{customer,worker}/reviews/{id}/reports` | Báo cáo `REVIEW` hoặc `RESPONSE` |
| POST | `/admin/reviews/{id}/moderation` | `HIDE`, `RESTORE` hoặc `DISMISS` |

Flyway `V20261218120000__booking_reviews.sql` tạo `booking_reviews`, `review_events`,
`review_reports` và `review_photos`. Ảnh lưu trong MySQL cùng giao dịch với đánh giá.
Các phiên bản và nhật ký chưa có chính sách tự động xóa. Cần tính dung lượng ảnh khi sao lưu.
