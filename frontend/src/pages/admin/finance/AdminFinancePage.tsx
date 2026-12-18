import { NavLink, useParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { cn } from '@/lib/utils';
import {
  AuditSection,
  DebtsSection,
  DepositsSection,
  DisputesSection,
  OverviewSection,
  PolicySection,
  ReconciliationSection,
  RefundsSection,
  SettlementsSection,
  WithdrawalsSection,
} from '@/pages/admin/finance/sections';
import { PaymentDetailView, PaymentsSection } from '@/pages/admin/finance/payments';
import { WalletDetailView, WalletsSection } from '@/pages/admin/finance/wallets';

const FINANCE_SECTIONS = [
  { key: 'overview', label: 'Tổng quan' },
  { key: 'payments', label: 'Thanh toán' },
  { key: 'wallets', label: 'Ví thợ' },
  { key: 'debts', label: 'Công nợ' },
  { key: 'deposits', label: 'Nạp tiền' },
  { key: 'withdrawals', label: 'Rút tiền' },
  { key: 'settlements', label: 'Đối soát thu nhập' },
  { key: 'refunds', label: 'Hoàn tiền' },
  { key: 'disputes', label: 'Tranh chấp' },
  { key: 'reconciliation', label: 'Đối soát VNPay' },
  { key: 'policy', label: 'Chính sách' },
  { key: 'audit', label: 'Nhật ký' },
] as const;

type SectionKey = (typeof FINANCE_SECTIONS)[number]['key'];

const SECTIONS: Record<SectionKey, () => React.ReactNode> = {
  overview: OverviewSection,
  payments: PaymentsSection,
  wallets: WalletsSection,
  debts: DebtsSection,
  deposits: DepositsSection,
  withdrawals: WithdrawalsSection,
  settlements: SettlementsSection,
  refunds: RefundsSection,
  disputes: DisputesSection,
  reconciliation: ReconciliationSection,
  policy: PolicySection,
  audit: AuditSection,
};

/** /admin/finance/:section and the payment/wallet detail pages. */
export function AdminFinancePage() {
  const { section = 'overview', id } = useParams();
  const key = (section in SECTIONS ? section : 'overview') as SectionKey;
  const title = FINANCE_SECTIONS.find((item) => item.key === key)?.label ?? 'Tổng quan';
  const detailId = id ? Number(id) : undefined;
  const Section = SECTIONS[key];
  return (
    <div className="grid gap-6">
      <PageHeader
        eyebrow="Quản trị tài chính"
        title={title}
        description="Mọi điều chỉnh là bút toán bù trừ có lý do và được ghi nhật ký; không có thao tác sửa số dư trực tiếp."
      />
      <nav aria-label="Mục tài chính" className="-mx-1 overflow-x-auto pb-1">
        <ul className="flex w-max gap-2 px-1">
          {FINANCE_SECTIONS.map((item) => (
            <li key={item.key}>
              <NavLink
                to={`/admin/finance/${item.key}`}
                className={({ isActive }) =>
                  cn(
                    'inline-flex h-9 items-center rounded-full border px-4 text-sm font-semibold whitespace-nowrap outline-none focus-visible:ring-[3px] focus-visible:ring-ring/40',
                    isActive || (item.key === 'overview' && key === 'overview')
                      ? 'border-highlight bg-highlight text-highlight-foreground'
                      : 'bg-card hover:bg-accent',
                  )
                }
              >
                {item.label}
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>
      {key === 'payments' && detailId ? (
        <PaymentDetailView id={detailId} />
      ) : key === 'wallets' && detailId ? (
        <WalletDetailView id={detailId} />
      ) : (
        <Section />
      )}
    </div>
  );
}
