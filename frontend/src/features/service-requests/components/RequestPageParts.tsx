import { ArrowLeft } from 'lucide-react';
import { Link } from 'react-router';
import { buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { REQUEST_ROUTES } from '@/features/service-requests/request-routes';

export function BackToRequests() {
  return (
    <Link
      to={REQUEST_ROUTES.list}
      className={buttonVariants({ variant: 'ghost', size: 'sm', className: '-ml-2 w-fit' })}
    >
      <ArrowLeft aria-hidden="true" /> Yêu cầu của tôi
    </Link>
  );
}

export function RequestNotFound() {
  return (
    <Card>
      <CardContent className="grid justify-items-start gap-3">
        <h1 className="text-2xl font-bold">Không tìm thấy yêu cầu</h1>
        <p className="text-muted-foreground">
          Yêu cầu không tồn tại hoặc không thuộc tài khoản của bạn.
        </p>
        <Link to={REQUEST_ROUTES.list} className={buttonVariants({ variant: 'outline' })}>
          Xem yêu cầu của tôi
        </Link>
      </CardContent>
    </Card>
  );
}
