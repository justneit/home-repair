# Homivo — Ghép thợ và đề xuất báo giá

## Mục tiêu và đơn vị xếp hạng

Mỗi lần đọc một yêu cầu, hệ thống trả lời hai câu hỏi riêng.

1. Trong số thợ có thể nhận việc, ai phù hợp với yêu cầu? Chủ yêu cầu xem tối đa N hồ sơ, kể cả người chưa báo giá. Việc xuất hiện trong danh sách không gửi lời mời, giữ lịch hay tạo đơn.
2. Trong số báo giá đã gửi, báo giá nào phù hợp nhất? Chỉ báo giá hợp lệ đứng đầu và đạt ngưỡng mới có nhãn **Homivo đề xuất**. Một thợ chưa báo giá dù đứng đầu danh sách hồ sơ cũng không thể được chọn.

Đây là mô hình ra quyết định đa tiêu chí theo quy tắc (Weighted Scoring Model, WSM). Điểm biểu thị mức phù hợp theo cấu hình. Không diễn giải điểm 80 là xác suất thành công 80%. Giá không tham gia WSM. Khách vẫn có thể chọn giá thấp hơn, hẹn sớm hơn hoặc ưu tiên kinh nghiệm.

## Tập ứng viên

Backend kiểm tra quyền sở hữu yêu cầu, trạng thái OPEN, thời hạn và danh mục đang hoạt động. Mỗi ứng viên phải đồng thời thỏa các điều kiện sau.

- Tài khoản WORKER đang ACTIVE, hồ sơ AVAILABLE, xác minh APPROVED và đơn đã được duyệt có đúng danh mục dịch vụ. Áp dụng quyết định xác minh danh tính và chuyên môn đang hiệu lực của Homivo, kể cả phê duyệt thủ công theo [quy trình xác minh](worker-verification.md). Bản sửa đang chờ duyệt không cấp thêm kỹ năng.
- Đúng mã tỉnh và đúng mã phường hoặc đã đăng ký phục vụ cả tỉnh. Khoảng cách gần không thay thế điều kiện này.
- Phù hợp với [quy tắc ví](finance.md). Dùng Standing và chính sách phí hiện hành để kiểm tra khóa ví, nợ quá hạn, hạn mức và sức chứa hoa hồng. Trước khi có báo giá, kiểm tra khả năng nhận mức tiền công tối thiểu hợp lệ 10.000 đồng. Khi có báo giá, dùng tiền công thực tế.
- Không trùng lịch giữ chỗ CONFIRMED, ON_THE_WAY, ARRIVED, IN_PROGRESS. Với giờ bắt đầu t và thời lượng m, loại nếu một ca có đầu ca trước t + m + 15 phút và cuối ca sau t − 15 phút. Khoảng cách đúng 15 phút được phép. Quy đổi giờ Việt Nam sang UTC qua Booking.instantOf. Đọc trường giờ qua JPA để thống nhất với luồng đặt lịch.
- SPECIFIC kiểm tra thời điểm khách yêu cầu, dùng thời lượng báo giá hoặc mức tối thiểu 15 phút khi chưa biết thời lượng. Với ASAP, TODAY, FLEXIBLE chưa có giờ cụ thể nên chỉ có thể kiểm tra khối lượng việc và thời hạn. Khi có báo giá, kiểm tra thêm toàn bộ lịch thợ đề nghị và loại báo giá hết hạn (đã qua 48 giờ từ lần cập nhật hoặc còn dưới 30 phút trước lịch).
- Nếu quản trị viên đặt giới hạn ca L > 0, chỉ xếp hạng thợ đang giữ dưới L ca. L mặc định bằng 0, không giới hạn. Đây là điều kiện hiển thị đề xuất. Không thay đổi quyền giao dịch của các báo giá hợp lệ theo [chính sách báo giá](quotations.md).

Không có trọng số nào cho phép bỏ qua các điều kiện trên. Khi xác nhận, backend vẫn khóa bản ghi, kiểm tra phiên bản báo giá, trạng thái, hồ sơ, thanh toán, lịch đề nghị và khả năng giữ phí theo luồng đặt lịch hiện có. Điểm và lịch sử đề xuất không phải đầu vào của API xác nhận. Khách có thể đồng ý giờ khác giờ mong muốn nếu giờ đề nghị hợp lệ.

## Chuẩn hóa về [0, 100]

| Tiêu chí | Trọng số mặc định | Công thức |
| --- | ---: | --- |
| S — chuyên môn | 30% | S = 90 + 10 × min(1, k / 3). Sau bước duyệt đúng dịch vụ, k là số đánh giá công khai từ 4 sao có nhãn WORKMANSHIP của dịch vụ này. |
| D — khoảng cách | 25% | D = 100 × max(0, 1 − d / B). B mặc định 30 km, là mốc hết điểm khoảng cách. |
| R — uy tín | 20% | R = c × 20 × r + (1 − c) × P, với c = 0,6 + 0,3 × n / (n + 5). |
| A — lịch | 15% | A = a / (1 + 0,25 × w). w là số ca giữ lịch. a bằng 70 khi báo giá đổi giờ SPECIFIC, còn lại bằng 100. |
| E — kinh nghiệm | 10% | E = 100 × min(1, j / J). j là số booking COMPLETED cùng danh mục, J mặc định 20. |

**Khoảng cách.** Đổi vĩ độ φ và kinh độ λ sang radian. Đặt h = sin²(Δφ/2) + cos(φ₁) cos(φ₂) sin²(Δλ/2). Công thức Haversine cho d = round(2 × 6371 × asin(√clamp(h, 0, 1))) km. Dùng d đã làm tròn cho cả điểm, sắp xếp và hiển thị. Khoảng cách đường chim bay không phản ánh tuyến đường hoặc giao thông.

**Uy tín.** n và r là số lượng và trung bình sao của đánh giá đang công khai trên toàn hồ sơ. P = 100 × C / (C + F), với C là tổng số việc hoàn thành, F là số việc hủy vì WORKER_CANCELLED hoặc WORKER_NO_SHOW theo [quy tắc uy tín](reviews.md). Khi chỉ có một nguồn thì dùng 20r hoặc P. Khi không có cả hai thì bỏ R. Ẩn đánh giá làm mất cả số sao và đóng góp tay nghề của đánh giá đó trong lần tính tiếp theo.

**Tổng hợp.** Với đủ dữ liệu, M = 0,30S + 0,25D + 0,20R + 0,15A + 0,10E. Với tập tiêu chí quan sát được I, M = Σ(wᵢ × xᵢ) / Σwᵢ trên I. Không có một trong hai tọa độ thì bỏ D. Không gán số sao hoặc vị trí giả định. Không có việc hoàn thành trên nền tảng là số đếm 0 có thật. Số năm kinh nghiệm chung chỉ dùng trong hồ sơ. Thợ mới được ghi nhận chuyên môn đã duyệt, không phải có đánh giá mới được tham gia.

**Xếp hạng.** Làm tròn tổng một lần đến hai chữ số thập phân, giảm dần theo M rồi tăng dần theo ID hồ sơ. So ngưỡng tối thiểu (mặc định 0) và lấy N người đầu (mặc định 5). Thứ tự ID ổn định có thể ưu tiên hồ sơ cũ khi bằng điểm. Sắp xếp báo giá theo sao, số việc, khoảng cách dùng dữ liệu của ứng viên đủ điều kiện, đưa giá trị thiếu xuống cuối, phá hòa theo mã báo giá. Giữ nhóm đã chấp nhận, đang mở, đã đóng theo luồng cũ.

## API và giao diện

Các đường dẫn dưới đây có tiền tố `/api/v1`.

| Vai trò | API | Hành vi |
| --- | --- | --- |
| Chủ yêu cầu | GET `/customer/service-requests/{id}/recommendations` | Hồ sơ Top-N, điểm, lý do, mã báo giá nếu có. Yêu cầu của người khác trả 404. |
| Chủ yêu cầu | GET `/customer/service-requests/{id}/quotations` | Bổ sung match và recommended. Giao diện mặc định RECOMMENDED. Vẫn hỗ trợ PRICE, RATING, DISTANCE, EXPERIENCE, APPOINTMENT, NEWEST. |
| HomiPro | GET `/worker/jobs` | Lọc dịch vụ, địa bàn, tình trạng ví, hạn và trùng lịch trước phân trang. RECOMMENDED ưu tiên danh mục từng hoàn thành, sau đó lịch cụ thể phù hợp, mới nhất và ID giảm dần. Không trả điểm khoảng cách có thể tiết lộ vị trí khách. |
| HomiPro đã duyệt | GET, PUT, DELETE `/worker/matching-origin` | Trạng thái đã lưu, lưu điểm tự nguyện, xóa điểm của chính mình. |
| ADMIN | GET, PUT `/admin/matching` | Trang Cài đặt hệ thống hiển thị 30 phiên bản gần nhất và 20 lần xếp hạng gần nhất. Gửi version, settings và reason dài 10–500 ký tự khi cập nhật. Xung đột phiên bản trả 409. |

Giao diện yêu cầu mở đọc lại danh sách mỗi phút. Mỗi lần đọc tính lại từ dữ liệu hiện tại. Không phục vụ điểm từ nhật ký. Cấu hình mới chỉ ảnh hưởng lần tính sau. Trọng số nguyên trong khoảng 0–100, tổng 100 và S + A + E phải có tổng trọng số dương để mẫu số luôn khác 0. N từ 1–50, điểm tối thiểu 0–100, B từ 1–500 km, J từ 1–1000, L từ 0–1000. Các hệ số còn lại là giả định thiết kế, cần đánh giá bằng dữ liệu thực trước khi hiệu chỉnh.

## Lưu trữ, đánh giá và giới hạn

- Flyway `V20261228163000__worker_matching.sql` thêm matching_origins, matching_policies, matching_history. Nhật ký lưu phạm vi, yêu cầu, phiên bản cấu hình, thời gian, Top-N cùng các điểm thành phần, lý do và phiên bản báo giá. Bỏ qua bản ghi liên tiếp giống nhau. Nhật ký quản trị lưu người thay đổi, lý do và giá trị trước/sau. Dữ liệu lịch sử vẫn phản ánh thời điểm đề xuất.
- Chỉ số quản trị đếm yêu cầu có báo giá đứng đầu trong lần so sánh gần nhất và bao nhiêu trong số đó hiện có accepted_quotation_id trùng mã báo giá đứng đầu. Mỗi yêu cầu tính một lần, gồm cả yêu cầu chưa chốt. Đây là chỉ số mô tả, không chứng minh tác động nhân quả và không phân biệt lần sửa cùng mã báo giá.
- Điểm xuất phát do thợ chủ động lưu từ thiết bị. Giao diện bỏ vị trí có sai số trên 1 km. Làm tròn tọa độ đến 0,01 độ trước khi gửi và khi lưu. Không dùng địa chỉ xác minh hoặc GPS dẫn đường. API công khai không trả tọa độ gốc. Điểm đã lưu có thể lỗi thời hoặc do thiết bị báo sai. Người dùng có thể xóa để ngừng dùng trong các lần tính mới. Cần HTTPS hoặc localhost để trình duyệt cho phép định vị.
- Không dùng tuổi, giới tính, tên, tài liệu định danh hay thông tin nhạy cảm làm tiêu chí. GPS tự nguyện, số lượt đánh giá và lịch sử trên nền tảng có thể gây khác biệt giữa các nhóm thợ. Nên theo dõi tỷ lệ xuất hiện và tỷ lệ được chọn của thợ mới khi triển khai. Chưa có thử nghiệm trên lưu lượng sản xuất.
- MySQL 8 dùng truy vấn LATERAL tổng hợp theo hồ sơ. Kiểm tra lịch báo giá theo lô. Hàng đợi ưu tiên giữ tối đa N kết quả sau mỗi bước, chi phí chọn O(K log N) cho K ứng viên. So sánh Q báo giá giữ toàn danh sách O(Q log Q). Truy vấn lịch việc làm chỉ lấy thêm mã và giờ cho hôm nay và các ngày có ca, sau đó phân trang tối đa 50. Khi dữ liệu lớn cần đo thêm chi phí tổng hợp lịch sử, danh sách ID loại trừ và dung lượng nhật ký.
- Kiểm thử thuật toán trong MatchingModelTest, tích hợp trong QuotationIntegrationTest và BookingIntegrationTest. Frontend kiểm tra hiển thị, thiếu dữ liệu, sắp xếp và xác nhận trong Recommendations.test.tsx và Quotations.test.tsx. Chạy các lệnh kiểm tra trong README trên MySQL có tên kết thúc bằng `_test`.
