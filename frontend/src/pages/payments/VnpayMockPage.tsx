import { useMutation } from '@tanstack/react-query';
import { FlaskConical } from 'lucide-react';
import { useNavigate, useSearchParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { vnpayApi } from '@/features/finance/api';
import { ErrorText } from '@/features/finance/components/FinanceBits';
import { money } from '@/features/finance/labels';

/**
 * Local stand-in for the VNPay checkout when no Sandbox credentials are configured. The backend
 * only serves it in MOCK mode; it signs the result exactly like VNPay and delivers it to the IPN.
 */
export function VnpayMockPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const txnRef = params.get('txnRef') ?? '';
  const amount = Number(params.get('amount') ?? 0);
  const complete = useMutation({
    mutationFn: ({
      outcome,
      deliverIpn,
    }: {
      outcome: 'SUCCESS' | 'FAILED' | 'CANCELLED';
      deliverIpn: boolean;
    }) => vnpayApi.completeMock(txnRef, outcome, deliverIpn),
    onSuccess: (signed) => {
      void navigate(`/payments/vnpay-return?${new URLSearchParams(signed).toString()}`, {
        replace: true,
      });
    },
  });

  return (
    <div className="mx-auto grid w-full max-w-xl gap-6 px-4 py-8 sm:px-6 sm:py-12">
      <PageHeader eyebrow="Môi trường phát triển" title="Cổng thanh toán mô phỏng" />
      <Alert variant="warning">
        <FlaskConical aria-hidden="true" />
        <p>
          Chưa cấu hình VNPay Sandbox nên Homivo dùng cổng mô phỏng. Không có tiền thật được chuyển.
          Kết quả được ký giống VNPay và gửi tới IPN của máy chủ.
        </p>
      </Alert>
      <Card>
        <CardContent className="grid gap-4">
          <p className="text-sm text-muted-foreground">Số tiền</p>
          <p className="text-3xl font-bold tabular-nums">{money(amount)}</p>
          <p className="font-mono text-xs text-muted-foreground">Mã giao dịch: {txnRef}</p>
          <ErrorText error={complete.error} />
          <div className="flex flex-wrap gap-2">
            <Button
              disabled={!txnRef || complete.isPending}
              onClick={() => complete.mutate({ outcome: 'SUCCESS', deliverIpn: true })}
            >
              Thanh toán thành công
            </Button>
            <Button
              variant="outline"
              disabled={!txnRef || complete.isPending}
              onClick={() => complete.mutate({ outcome: 'FAILED', deliverIpn: true })}
            >
              Thanh toán thất bại
            </Button>
            <Button
              variant="ghost"
              disabled={!txnRef || complete.isPending}
              onClick={() => complete.mutate({ outcome: 'CANCELLED', deliverIpn: true })}
            >
              Hủy giao dịch
            </Button>
          </div>
          <details className="text-sm">
            <summary className="cursor-pointer rounded-lg font-semibold outline-none focus-visible:ring-[3px] focus-visible:ring-ring/40">
              Kiểm thử nâng cao
            </summary>
            <div className="mt-2 grid gap-2">
              <p className="text-muted-foreground">
                Thành công nhưng IPN bị mất: trang kết quả phải tự hỏi lại VNPay (querydr) thay vì
                tin tham số chuyển hướng.
              </p>
              <Button
                variant="outline"
                size="sm"
                className="justify-self-start"
                disabled={!txnRef || complete.isPending}
                onClick={() => complete.mutate({ outcome: 'SUCCESS', deliverIpn: false })}
              >
                Thành công, không gửi IPN
              </Button>
            </div>
          </details>
        </CardContent>
      </Card>
    </div>
  );
}
