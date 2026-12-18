import { ArrowUpRight, ClipboardCheck, Landmark, ListChecks } from 'lucide-react';
import { Link } from 'react-router';
import { IconTile } from '@/components/IconTile';
import { RoleHomePlaceholder } from '@/features/auth/components/RoleHomePlaceholder';

const SHORTCUTS = [
  {
    to: '/admin/finance',
    title: 'Tài chính',
    description: 'Thanh toán, ví thợ, công nợ, rút tiền, hoàn tiền, đối soát và chính sách phí.',
    icon: Landmark,
  },
  {
    to: '/admin/worker-verifications',
    title: 'Duyệt hồ sơ thợ',
    description: 'Xem, duyệt, từ chối hoặc thu hồi xác minh của thợ.',
    icon: ClipboardCheck,
  },
  {
    to: '/admin/service-categories',
    title: 'Danh mục dịch vụ',
    description: 'Thêm, sửa, kích hoạt hoặc ngừng các danh mục dịch vụ.',
    icon: ListChecks,
  },
];

export function AdminHomePage() {
  return (
    <RoleHomePlaceholder description="Đây là khu vực dành cho quản trị viên.">
      <div className="grid gap-4 sm:grid-cols-2">
        {SHORTCUTS.map(({ to, title, description, icon }) => (
          <Link
            key={to}
            to={to}
            className="group flex flex-col gap-6 rounded-3xl border bg-card p-6 transition-colors outline-none hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40"
          >
            <span className="flex items-start justify-between gap-4">
              <IconTile icon={icon} size="lg" />
              <ArrowUpRight
                className="size-5 text-muted-foreground transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5 group-hover:text-primary motion-reduce:transition-none"
                aria-hidden="true"
              />
            </span>
            <span className="grid gap-1">
              <span className="font-heading text-lg font-bold">{title}</span>
              <span className="text-sm text-muted-foreground">{description}</span>
            </span>
          </Link>
        ))}
      </div>
    </RoleHomePlaceholder>
  );
}
