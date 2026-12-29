import { Info } from 'lucide-react';
import { Alert } from '@/components/ui/alert';

/** How quotation prices work, shown wherever a customer compares or accepts them. */
export function EstimateNotice() {
  return (
    <Alert className="border-primary/15 bg-secondary text-secondary-foreground [&>svg]:text-primary">
      <Info aria-hidden="true" />
      <p>
        Giá báo là <strong>ước tính</strong>. Thợ có thể đề xuất điều chỉnh sau khi kiểm tra tại
        chỗ, nhưng chỉ áp dụng khi bạn đồng ý. Bạn không cần thanh toán trước hay đặt cọc.
      </p>
    </Alert>
  );
}
