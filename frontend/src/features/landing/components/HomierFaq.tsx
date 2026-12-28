import { ChevronDown, CircleHelp } from 'lucide-react';
import { Badge } from '@/components/ui/badge';

const questions = [
  {
    question: 'Đăng ký làm Homier cần chuẩn bị những gì?',
    answer:
      'Bạn cần đủ 18 tuổi, có email và số điện thoại. Hãy chuẩn bị ảnh đại diện và ảnh hai mặt CCCD. Nên dùng thiết bị có camera vì bạn có thể cần chụp khuôn mặt trực tiếp. Bạn cũng có thể đính kèm chứng chỉ nghề nếu có.',
  },
  {
    question: 'Tham gia Homivo có mất phí không?',
    answer:
      'Bạn không mất phí đăng ký. Khi khách thanh toán, Homivo tính hoa hồng trên tiền công và phí kiểm tra, không tính trên tiền vật tư.',
  },
  {
    question: 'Homivo giúp tôi tìm việc như thế nào?',
    answer:
      'Sau khi hồ sơ được duyệt, hãy bật trạng thái sẵn sàng nhận việc. Homivo sẽ hiển thị các yêu cầu phù hợp với chuyên môn và khu vực bạn đăng ký. Bạn chọn việc để gửi báo giá và nhận việc khi khách chọn báo giá của bạn.',
  },
  {
    question: 'Nếu khách hủy lịch hoặc có tranh chấp thì sao?',
    answer:
      'Khi khách hủy lịch, Homivo giải phóng khoản hoa hồng đã tạm giữ cho lịch đó. Nếu hai bên có bất đồng, bạn có thể mở tranh chấp từ trang chi tiết lịch hẹn và gửi thông tin để quản trị viên xem xét.',
  },
  {
    question: 'Tôi có cần nạp tiền trước khi nhận việc không?',
    answer:
      'Bạn không cần nạp tiền trước mỗi lần nhận việc. Nếu nợ hoa hồng đã quá hạn hoặc hạn mức còn lại không đủ cho việc mới, bạn cần kiểm tra và xử lý khoản nợ trong ví.',
  },
  {
    question: 'Tôi nhận tiền và rút tiền bằng cách nào?',
    answer:
      'Nếu khách trả tiền mặt, bạn nhận trực tiếp và cả hai cùng xác nhận trên Homivo. Với thanh toán qua VNPay, thu nhập được chuyển vào số dư khả dụng sau khi đối soát.',
  },
];

export function HomierFaq() {
  return (
    <section
      aria-labelledby="homier-faq"
      className="mt-16 bg-worker-intro px-4 py-12 sm:px-8 lg:mt-24 lg:py-16"
    >
      <div className="mx-auto max-w-3xl">
        <div className="text-center">
          <Badge
            variant="success"
            className="gap-2 border-transparent px-4 py-2 tracking-wide uppercase"
          >
            <CircleHelp aria-hidden="true" />
            Hỏi &amp; đáp
          </Badge>
          <h2 id="homier-faq" className="mt-4 text-2xl font-extrabold sm:text-3xl">
            Câu hỏi thường gặp cho Homier
          </h2>
          <p className="mt-3 text-muted-foreground">
            Những điều bạn cần biết khi đăng ký, nhận việc và thanh toán trên Homivo.
          </p>
        </div>
        <div className="mt-8 grid gap-4">
          {questions.map(({ question, answer }) => (
            <details key={question} name="homier-faq" className="group rounded-xl border bg-card">
              <summary className="flex cursor-pointer list-none items-center justify-between gap-4 rounded-xl px-5 py-5 font-semibold hover:text-success-strong focus-visible:ring-[3px] focus-visible:ring-ring/40 [&::-webkit-details-marker]:hidden">
                {question}
                <ChevronDown
                  aria-hidden="true"
                  className="size-5 shrink-0 text-success group-open:rotate-180 motion-safe:transition-transform"
                />
              </summary>
              <p className="px-5 pb-5 leading-relaxed text-muted-foreground">{answer}</p>
            </details>
          ))}
        </div>
      </div>
    </section>
  );
}
