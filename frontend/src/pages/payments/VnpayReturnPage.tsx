import { useQuery } from '@tanstack/react-query';
import { CheckCircle2, Clock, Info, XCircle } from 'lucide-react';
import { Link, useLocation } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Alert } from '@/components/ui/alert';
import { buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { financeKeys, vnpayApi } from '@/features/finance/api';
import { ProviderBadge } from '@/features/finance/components/FinanceBits';
import { financeError, money } from '@/features/finance/labels';
import type { ReturnStatus } from '@/features/finance/types';

/**
 * The page VNPay sends the browser back to. Its query string is only forwarded to the backend,
 * which verifies the signature and asks VNPay itself; the page never decides the result.
 */
export function VnpayReturnPage() {
  const { search } = useLocation();
  const role = useAuth().user?.role;
  const query = search.startsWith('?') ? search.slice(1) : search;
  const txnRef = new URLSearchParams(query).get('vnp_TxnRef') ?? '';
  const result = useQuery({
    queryKey: financeKeys.payment(txnRef),
    queryFn: () =>
      query.includes('vnp_SecureHash') ? vnpayApi.returned(query) : vnpayApi.status(txnRef),
    enabled: txnRef !== '',
    retry: false,
    // Keep asking while the IPN is still on its way.
    refetchInterval: (state) => (state.state.data?.status === 'PENDING' ? 3000 : false),
  });

  return (
    <div className="mx-auto grid w-full max-w-xl gap-6 px-4 py-8 sm:px-6 sm:py-12">
      <PageHeader eyebrow="Thanh toán" title="Kết quả giao dịch VNPay" />
      {!txnRef && (
        <Alert variant="destructive">
          <XCircle aria-hidden="true" />
          <p>Thiếu mã giao dịch.</p>
        </Alert>
      )}
      {result.isPending && txnRef && (
        <p role="status" className="text-muted-foreground">
          Đang xác minh giao dịch với VNPay…
        </p>
      )}
      {result.isError && (
        <Alert variant="destructive">
          <XCircle aria-hidden="true" />
          <p>{financeError(result.error)}</p>
        </Alert>
      )}
      {result.data && <Outcome data={result.data} role={role} />}
    </div>
  );
}

function Outcome({ data, role }: { data: ReturnStatus; role: string | undefined }) {
  const back =
    data.purpose === 'DEPOSIT'
      ? { to: '/worker/wallet', label: 'Về ví của tôi' }
      : role === 'CUSTOMER'
        ? { to: '/customer/payments', label: 'Xem lịch sử thanh toán' }
        : { to: '/', label: 'Về trang chủ' };
  const what = data.purpose === 'DEPOSIT' ? 'Nạp tiền ví' : 'Thanh toán dịch vụ';
  return (
    <Card>
      <CardContent className="grid gap-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <p className="font-semibold">{what}</p>
          <ProviderBadge mode={data.mode} />
        </div>
        <p className="text-3xl font-bold tabular-nums">{money(data.amount)}</p>
        {data.status === 'SUCCEEDED' && (
          <Alert variant="success">
            <CheckCircle2 aria-hidden="true" />
            <p>Giao dịch thành công và đã được Homivo xác nhận.</p>
          </Alert>
        )}
        {data.status === 'PENDING' && (
          <Alert variant="info">
            <Clock aria-hidden="true" />
            <p>Đang chờ xác nhận từ VNPay. Trang sẽ tự cập nhật; bạn cũng có thể quay lại sau.</p>
          </Alert>
        )}
        {['FAILED', 'CANCELLED', 'EXPIRED'].includes(data.status) && (
          <Alert variant="destructive">
            <XCircle aria-hidden="true" />
            <p>
              {data.status === 'CANCELLED'
                ? 'Bạn đã hủy giao dịch. Chưa có khoản tiền nào bị trừ.'
                : data.status === 'EXPIRED'
                  ? 'Giao dịch đã hết hạn. Vui lòng tạo giao dịch mới.'
                  : 'Giao dịch không thành công. Vui lòng thử lại.'}
            </p>
          </Alert>
        )}
        {data.status === 'MISMATCHED' && (
          <Alert variant="warning">
            <Info aria-hidden="true" />
            <p>Số tiền giao dịch không khớp. Quản trị viên sẽ kiểm tra và liên hệ với bạn.</p>
          </Alert>
        )}
        {!data.signatureValid && (
          <p className="text-sm text-muted-foreground">
            Thông tin chuyển hướng không hợp lệ nên chỉ hiển thị kết quả do máy chủ xác minh.
          </p>
        )}
        <p className="font-mono text-xs text-muted-foreground">Mã giao dịch: {data.txnRef}</p>
        <div className="flex flex-wrap gap-2">
          {data.bookingId && role === 'CUSTOMER' && (
            <Link className={buttonVariants({ variant: 'outline' })} to={`/customer/payments`}>
              Hóa đơn của tôi
            </Link>
          )}
          <Link className={buttonVariants()} to={back.to}>
            {back.label}
          </Link>
        </div>
      </CardContent>
    </Card>
  );
}
