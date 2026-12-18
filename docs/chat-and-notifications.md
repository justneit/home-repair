# Tin nhắn dịch vụ và thông báo Homivo

Khách hàng và thợ có thể mở **Tin nhắn** từ thanh điều hướng, báo giá và lịch dịch vụ. Cuộc trò
chuyện được tạo khi thợ gửi báo giá đầu tiên và gắn với yêu cầu cùng hai tài khoản tham gia.
Việc chấp nhận báo giá và tạo lịch dịch vụ giữ nguyên cuộc trò chuyện. Khi thợ gửi lại báo giá
hợp lệ, cặp người dùng tiếp tục trao đổi trong cùng cuộc trò chuyện. Tin nhắn của mỗi lượt báo
giá vẫn có thời hạn riêng.

Chuông thông báo hiển thị số chưa đọc và thông báo gần đây. Trang lịch sử có bộ lọc tất cả,
đã đọc và chưa đọc. Cả khách hàng, thợ và quản trị viên đều có thể đánh dấu từng mục hoặc tất cả
đã đọc. Thông báo lưu ngữ cảnh và đường dẫn dịch vụ. Thông báo tin nhắn chỉ lưu mô tả chung và
đường dẫn, không lưu nội dung hoặc ảnh đính kèm.

## Chính sách lưu giữ tin nhắn

| Giai đoạn | Quyền truy cập |
| --- | --- |
| Đang hoạt động | Cả hai bên có thể xem và gửi tin sau khi có báo giá, trong quá trình làm dịch vụ và cả khi đang chờ thanh toán. |
| Sau khi hoàn thành | Cả hai bên vẫn được gửi tin trong 24 giờ sau thời điểm lịch dịch vụ chuyển sang `COMPLETED`. |
| Chỉ xem | Bắt đầu khi hết thời gian nhắn sau hoàn thành, báo giá bị rút, bị từ chối hoặc không được chọn, hoặc yêu cầu hay dịch vụ bị hủy, chấm dứt hoặc chuyển sang tranh chấp. Hai bên có 30 ngày kể từ lúc đóng để xem lịch sử. |
| Lưu trữ nội bộ | Sau thời hạn xem, cuộc trò chuyện biến mất khỏi giao diện của hai bên. API lịch sử và ảnh cũng hết quyền truy cập. Quản trị viên chỉ có thể mở bằng chứng theo một tranh chấp chưa giải quyết. |
| Xóa vĩnh viễn | Nội dung tin nhắn và ảnh được xóa theo lịch từ ngày thứ 90 kể từ lúc đóng. Yêu cầu, báo giá, lịch dịch vụ và các hồ sơ nghiệp vụ khác được giữ riêng. |

Tranh chấp chưa giải quyết tạm dừng việc xóa tin nhắn và ảnh của lượt báo giá liên quan. Thời hạn
xem của người tham gia vẫn áp dụng. Sau khi quản trị viên ghi nhận kết quả xử lý, lịch xóa tiếp
tục tính từ ngày đóng ban đầu. Nếu đã quá hạn, lần dọn dẹp kế tiếp sẽ xóa nội dung.
Trang **Tranh chấp dịch vụ** và API nội bộ ghi lại tài khoản quản trị viên, vụ việc, thao tác
và thời điểm mỗi lần đọc lịch sử, mở ảnh hoặc ghi nhận kết quả. Kết quả ở đây ghi nhận việc giải
quyết bên ngoài hệ thống và kết thúc thời gian giữ bằng chứng. Trạng thái đặt lịch vẫn theo
quy trình hiện có.

Homivo kiểm tra thời hạn ở từng API. Việc dọn dẹp định kỳ xử lý theo từng lượt báo giá, sau đó
xóa ảnh trên đĩa khi thao tác xóa trong MySQL đã commit. Tệp ảnh không còn tham chiếu, kể cả tệp
sót lại sau khi tiến trình bị gián đoạn, sẽ được thử xóa lại. Thông báo có vòng đời riêng và hiện
chưa có lịch xóa tự động.

| Biến môi trường | Mặc định |
| --- | --- |
| `APP_CHAT_COMPLETION_GRACE` | `24h` |
| `APP_CHAT_HISTORY_RETENTION` | `30d` |
| `APP_CHAT_PURGE_RETENTION` | `90d` |
| `APP_CHAT_CLEANUP_DELAY` | `1h` |

Các ảnh chat dùng thư mục riêng `chat-images/` bên dưới `APP_STORAGE_ROOT`. Mỗi tin có tối đa một
ảnh JPEG, PNG hoặc WebP, tối đa 5 MB khi tải lên. Máy chủ kiểm tra định dạng theo nội dung và
loại bỏ siêu dữ liệu ảnh. Nội dung tin nhắn dài tối đa 2.000 ký tự. Giới hạn gửi là 25 tin đã lưu
trong 60 giây cho mỗi tài khoản. Bộ giới hạn dùng MySQL để áp dụng cả khi gửi vào nhiều cuộc trò
chuyện.

## API HTTP

Các đường dẫn bên dưới có tiền tố `/api/v1`. API sử dụng JWT bearer. Cursor trả về dưới tên
`next`, dùng cho tham số được ghi trong bảng. Cursor trống khi đã hết dữ liệu.

| Phương thức và đường dẫn | Nội dung |
| --- | --- |
| `GET /chat/retention` | Thời hạn áp dụng, tính bằng giây. |
| `GET /chat/conversations?q&after` | Danh sách cuộc trò chuyện đang hoạt động hoặc còn thời hạn xem, tìm theo tên hay tiêu đề dịch vụ. |
| `GET /chat/requests/{id}/conversations` | Các cuộc trò chuyện người dùng được xem của một yêu cầu. |
| `POST /customer/service-requests/{requestId}/quotations/{quotationId}/reject` | Từ chối báo giá đang mở và chuyển cuộc trò chuyện sang chỉ xem. Nhận JSON `{"revision":1}`. |
| `GET /chat/unread` | Tổng số tin chưa đọc trong cuộc trò chuyện còn quyền xem. |
| `GET /chat/conversations/{id}/messages?before` | Thông tin cuộc trò chuyện và tối đa 40 tin theo thứ tự mới nhất trước, kèm con trỏ đã đọc của người kia. |
| `POST /chat/conversations/{id}/messages` | Multipart gồm `quotationId`, UUID `clientId`, `body` và tùy chọn `image`. Dùng cùng UUID khi gửi lại cùng tin. |
| `PUT /chat/conversations/{id}/read?through={messageId}` | Di chuyển con trỏ đã đọc đến tin đã thấy. |
| `GET /chat/conversations/{id}/messages/{messageId}/image` | Ảnh riêng có xác thực và `Cache-Control: private, no-store`. |
| `GET /notifications?filter=ALL|UNREAD|READ&before` | Lịch sử thông báo của người dùng. |
| `GET /notifications/unread` | Tổng số thông báo chưa đọc. |
| `PUT /notifications/{id}/read` · `PUT /notifications/read` | Đánh dấu từng mục hoặc toàn bộ đã đọc. |
| `GET /admin/chat/disputes?before` | Danh sách tranh chấp đang mở có cuộc trò chuyện. |
| `GET /admin/chat/disputes/{booking}/messages?before` | Xem bằng chứng của tranh chấp chưa giải quyết, có ghi nhật ký. |
| `GET /admin/chat/disputes/{booking}/messages/{message}/image` | Mở ảnh bằng chứng, có ghi nhật ký. |
| `PUT /admin/chat/disputes/{booking}/resolution` | Ghi nhận kết quả xử lý, nhận JSON `{"note":"…"}`, tối đa 500 ký tự. |

Khi có hồ sơ khiếu nại đang mở (`dispute_cases`), cuộc trò chuyện được giữ lại, không bị xóa theo
thời hạn lưu trữ, và quản trị viên được xem như bằng chứng (có ghi nhật ký). Các thời hạn chat có
thể chỉnh trong **Quản trị › Cài đặt hệ thống**; xem [docs/admin.md](admin.md).

Chat trả `404` nếu người gọi không phải thành viên hoặc lịch sử đã hết thời hạn xem. Cuộc trò
chuyện chỉ xem trả `409 CHAT_CLOSED` khi gửi tin mới. Quá giới hạn gửi trả `429 CHAT_RATE_LIMITED`.
Trang Swagger trong dev mô tả các API HTTP.

## WebSocket và tích hợp sự kiện

- Kết nối STOMP 1.2 tại `/api/v1/realtime` từ origin được phép. Đặt
  `Authorization: Bearer …` trong frame `CONNECT`. Phiên socket hết hạn cùng access token.
- Đăng ký `/user/queue/changes` với ID `changes` và `/user/queue/chat-acks` với ID `chat-acks`.
  Sau đó đăng ký `/app/ready` với ID `ready` để xác nhận kênh đã sẵn sàng.
  Mỗi người chỉ nhận tín hiệu của tài khoản mình. `changes` có giá trị `chat` hoặc
  `notifications`. Không có nội dung tin nhắn trong tín hiệu.
- Gửi JSON `{conversationId, quotationId, clientId, body}` với `content-type:application/json`
  đến `/app/chat.send`. Sau khi lưu, máy chủ phản hồi về phiên gửi với
  `{clientId, messageId, error}`. Ảnh dùng HTTP multipart. Khi mất xác nhận socket, frontend
  thử lại qua HTTP cùng UUID. Máy chủ kiểm tra thành viên và trạng thái ở cả hai đường gửi.
- Frontend tải lại dữ liệu khi nhận tín hiệu, khi kết nối lại và theo chu kỳ để bắt kịp tín hiệu
  bị bỏ lỡ. Broker chạy trong tiến trình Spring. Một cụm nhiều máy chủ sẽ cần cơ chế phân phối
  sự kiện và kho tệp dùng chung.
- Các module có thể gọi `NotificationService.notify` trong giao dịch nghiệp vụ, với khóa ổn định
  theo sự kiện và người nhận. Bản ghi và thay đổi nghiệp vụ commit cùng nhau. Tín hiệu realtime
  chỉ gửi sau commit. Khóa duy nhất chặn ghi trùng, thông báo tin nhắn chưa đọc được gộp theo
  cuộc trò chuyện, và người thực hiện không nhận thông báo cho chính hành động của mình.
- Module lịch dịch vụ hiện kết thúc luồng xác nhận tại `AWAITING_PAYMENT`. Giai đoạn
  `COMPLETED` và khoảng thời gian sau hoàn thành áp dụng khi module thanh toán tương lai
  chuyển trạng thái. Không có thanh toán trong module này.

## Migration và kiểm thử

`V20261205120000__create_chat_and_notifications.sql` tạo bảng cuộc trò chuyện, tin nhắn,
giới hạn gửi, thông báo, kết quả xử lý tranh chấp và nhật ký quản trị. Migration bổ sung cuộc
trò chuyện cho các cặp khách hàng và thợ đã có báo giá.
`V20261205120100__allow_customer_quotation_rejection.sql` bổ sung lý do đóng báo giá khi khách
hàng từ chối. Cả hai migration giữ nguyên các hồ sơ nghiệp vụ cũ.

Kiểm thử tích hợp dùng MySQL test riêng và các phiên WebSocket độc lập. Các mốc thời gian của
lịch dịch vụ được đặt trước trong dữ liệu kiểm thử để kiểm tra thời gian cho phép gửi tin, thời
hạn xem, xóa ảnh, giữ dữ liệu tranh chấp và xóa sau khi giải quyết mà không cần đợi theo thời
gian thực.
