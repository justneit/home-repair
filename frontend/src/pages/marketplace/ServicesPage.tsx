import { ArrowUpRight, Check, MapPin, Wallet } from 'lucide-react';
import { Link } from 'react-router';
import { IconTile } from '@/components/IconTile';
import { PageHeader } from '@/components/PageHeader';
import { buttonVariants } from '@/components/ui/button';
import { Card, CardTitle } from '@/components/ui/card';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { newRequestLink } from '@/features/landing/landing-links';
import { useActiveServiceCategories } from '@/features/service-categories/api/use-active-service-categories';
import { ServiceCategoryGrid } from '@/features/service-categories/components/ServiceCategoryGrid';

export function ServicesPage() {
  const { user } = useAuth();
  const categories = useActiveServiceCategories();
  return (
    <section className="mx-auto grid max-w-7xl gap-6 px-5 py-6 sm:px-8 sm:py-9 lg:px-10">
      <PageHeader
        className="rounded-3xl bg-primary p-5 text-primary-foreground sm:flex-col sm:items-start md:p-8 lg:flex-row lg:items-center [&_p]:text-primary-foreground/90"
        title="Dịch vụ sửa chữa"
        description="Chọn việc cần sửa để nhận báo giá từ thợ trong khu vực."
        actions={
          <Link
            to={newRequestLink(user)}
            className={buttonVariants({
              variant: 'highlight',
              className: 'px-3 focus-visible:ring-highlight/60 sm:px-4',
            })}
          >
            Gửi yêu cầu <ArrowUpRight aria-hidden="true" className="hidden sm:block" />
          </Link>
        }
      />
      <ServiceCategoryGrid categories={categories} getHref={(id) => newRequestLink(user, id)} />
      <ServiceInformation />
    </section>
  );
}

const paymentNotes = [
  'Gửi yêu cầu miễn phí. Bạn có thể so sánh báo giá trước khi chọn thợ.',
  'Tiền công chưa bao gồm vật tư. Tổng tiền dự kiến gồm tiền công và chi phí vật tư (nếu có).',
  'Nếu chi phí thay đổi, thợ cần bạn đồng ý trước khi áp dụng giá mới.',
  'Kiểm tra hóa đơn trước khi trả tiền mặt cho thợ.',
];

function ServiceInformation() {
  return (
    <div className="grid gap-4 lg:grid-cols-[3fr_2fr]">
      <Card className="gap-4 bg-secondary p-5 sm:p-6">
        <div className="flex items-center gap-3">
          <IconTile icon={Wallet} className="bg-card" />
          <CardTitle as="h2" className="text-xl text-primary">
            Chi phí và thanh toán
          </CardTitle>
        </div>
        <ul className="grid gap-2.5 text-sm leading-relaxed">
          {paymentNotes.map((note) => (
            <li key={note} className="flex items-start gap-2.5">
              <Check aria-hidden="true" className="mt-1 size-4 shrink-0 text-success-strong" />
              {note}
            </li>
          ))}
        </ul>
      </Card>
      <Card className="gap-4 p-5 sm:p-6">
        <div className="flex items-center gap-3">
          <IconTile icon={MapPin} />
          <CardTitle as="h2" className="text-xl text-primary">
            Khu vực phục vụ
          </CardTitle>
        </div>
        <div className="grid gap-2.5 text-sm leading-relaxed">
          <p>Khi gửi yêu cầu, hãy chọn đúng tỉnh, thành phố và phường, xã nơi cần sửa chữa.</p>
          <p>
            Homivo sẽ hiển thị yêu cầu cho thợ có chuyên môn phù hợp và đang nhận việc tại khu vực
            bạn chọn.
          </p>
        </div>
      </Card>
    </div>
  );
}
