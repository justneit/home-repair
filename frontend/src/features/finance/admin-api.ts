import type {
  BankAccount,
  CashPayment,
  Debt,
  Invoice,
  Page,
  PaymentDispute,
  Refund,
  WalletSummary,
  WalletTransaction,
  Withdrawal,
} from '@/features/finance/types';
import { apiClient } from '@/services/api-client';

const BASE = '/v1/admin/finance';

export interface Overview {
  commissionEarned: number;
  commissionOutstanding: number;
  commissionCollected: number;
  commissionReversed: number;
  withdrawalFees: number;
  refundedToCustomers: number;
  customerRefundsPayable: number;
  pendingWorkerEarnings: number;
  availableWorkerFunds: number;
  lockedWorkerFunds: number;
  workerDeposits: number;
  outstandingDebt: number;
  overdueDebt: number;
  simulatedPayoutObligations: number;
  withdrawalsInProgress: number;
  paidOnline: number;
  paidCash: number;
  invoicesUnpaid: number;
  invoicesPaid: number;
  openDisputes: number;
  pendingRefunds: number;
  cashToReview: number;
  pendingOnline: number;
  providerMode: 'SANDBOX' | 'MOCK';
  months: { month: string; payments: number; gross: number; commission: number }[];
}

export interface PaymentRow {
  invoiceId: number;
  bookingId: number;
  requestTitle: string;
  customerName: string;
  workerName: string;
  status: Invoice['status'];
  paymentMethod: 'VNPAY' | 'CASH' | null;
  totalAmount: number;
  commissionAmount: number;
  paidAmount: number;
  refundedAmount: number;
  receiptNumber: string | null;
  issuedAt: string;
  paidAt: string | null;
}

export interface AdminAttempt {
  id: number;
  purpose: 'INVOICE' | 'DEPOSIT';
  invoiceId: number | null;
  depositId: number | null;
  mode: 'SANDBOX' | 'MOCK';
  txnRef: string;
  amount: number;
  status: string;
  responseCode: string | null;
  transactionStatus: string | null;
  excessAmount: number;
  resultSource: string | null;
  failureReason: string | null;
  createdAt: string;
  expiresAt: string;
  processedAt: string | null;
}

export interface ProviderEvent {
  id: number;
  txnRef: string;
  kind: string;
  signatureValid: boolean;
  outcome: string;
  createdAt: string;
}

export interface AdminInvoice {
  id: number;
  status: Invoice['status'];
  laborAmount: number;
  materialAmount: number;
  inspectionFeeAmount: number;
  totalAmount: number;
  commissionableAmount: number;
  commissionAmount: number;
  commissionReversed: number;
  paidAmount: number;
  refundedAmount: number;
  refundedCommissionable: number;
  paymentMethod: 'VNPAY' | 'CASH' | null;
}

export interface PaymentDetail {
  payment: PaymentRow;
  invoice: AdminInvoice;
  attempts: AdminAttempt[];
  cash: CashPayment | null;
  refunds: Refund[];
  disputes: PaymentDispute[];
  ledger: WalletTransaction[];
  providerEvents: ProviderEvent[];
}

export interface WalletRow {
  walletId: number;
  profileId: number;
  workerName: string;
  email: string;
  status: 'ACTIVE' | 'FROZEN';
  available: number;
  pending: number;
  deposit: number;
  locked: number;
  debt: number;
  reserved: number;
  overdue: number;
  restricted: boolean;
}

export interface WalletDetail {
  wallet: WalletRow;
  summary: WalletSummary;
  debts: Debt[];
  ledger: WalletTransaction[];
}

export interface DebtRow {
  id: number;
  walletId: number;
  workerName: string;
  kind: string;
  bookingId: number | null;
  originalAmount: number;
  outstandingAmount: number;
  status: string;
  dueAt: string;
  overdue: boolean;
  createdAt: string;
}

export interface DepositRow {
  id: number;
  walletId: number;
  workerName: string;
  amount: number;
  status: string;
  appliedToDebt: number;
  creditedToDeposit: number;
  txnRef: string | null;
  providerMode: string | null;
  createdAt: string;
  completedAt: string | null;
}

export interface EarningRow {
  id: number;
  walletId: number;
  workerName: string;
  bookingId: number;
  amount: number;
  remainingAmount: number;
  status: string;
  settleAfter: string;
  settledAt: string | null;
  holdReason: string | null;
}

export interface AuditRow {
  id: number;
  actorName: string | null;
  actorRole: string;
  action: string;
  targetType: string;
  targetId: number | null;
  reason: string | null;
  details: string | null;
  createdAt: string;
}

export interface Integrity {
  consistent: boolean;
  problems: string[];
  checkedWallets: number;
  checkedTransactions: number;
}

export interface Policy {
  id: number;
  commissionRateBps: number;
  debtLimit: number;
  debtRepaymentDays: number;
  minDeposit: number;
  minWithdrawal: number;
  settlementHours: number;
  withdrawalFee: number;
  cancellationFee: number;
  reason: string | null;
  createdAt: string;
  createdBy: string | null;
}

export interface DisputedBooking {
  bookingId: number;
  requestTitle: string;
  laborCost: number;
  materialCost: number;
  inspectionFee: number | null;
  reason: string | null;
  openedAt: string | null;
  customerName: string;
  workerName: string;
}

async function get<T>(url: string, params?: object) {
  return (await apiClient.get<T>(`${BASE}${url}`, { params })).data;
}
async function post<T>(url: string, body?: unknown) {
  return (await apiClient.post<T>(`${BASE}${url}`, body)).data;
}

const clean = (value?: string) => (value ? value : undefined);

export const adminFinanceApi = {
  overview: () => get<Overview>('/overview'),
  integrity: () => get<Integrity>('/integrity'),
  payments: (status: string, method: string, q: string, page: number) =>
    get<Page<PaymentRow>>('/payments', {
      status: clean(status),
      method: clean(method),
      q: clean(q),
      page,
      size: 20,
    }),
  payment: (id: number) => get<PaymentDetail>(`/payments/${id}`),
  resolveCash: (id: number, paid: boolean, reason: string) =>
    post<PaymentDetail>(`/payments/${id}/cash-resolution`, { paid, reason }),
  refund: (id: number, commissionableAmount: number, materialAmount: number, reason: string) =>
    post<Refund>(`/payments/${id}/refunds`, { commissionableAmount, materialAmount, reason }),
  reconciliation: () => get<AdminAttempt[]>('/reconciliation'),
  reconcile: (txnId: number) => post<AdminAttempt>(`/reconciliation/${txnId}`),
  wallets: (q: string, restricted: boolean, page: number) =>
    get<Page<WalletRow>>('/wallets', { q: clean(q), restricted, page, size: 20 }),
  wallet: (id: number) => get<WalletDetail>(`/wallets/${id}`),
  adjust: (
    id: number,
    body: { bucket: string; direction: string; amount: number; reason: string },
  ) => post<WalletDetail>(`/wallets/${id}/adjustments`, body),
  freeze: (id: number, frozen: boolean, reason: string) =>
    post<WalletDetail>(`/wallets/${id}/status`, { frozen, reason }),
  refundDeposit: (id: number, amount: number, reason: string) =>
    post<WalletDetail>(`/wallets/${id}/deposit-refunds`, { amount, reason }),
  debts: (overdue: boolean) => get<DebtRow[]>('/debts', { overdue }),
  deposits: (status: string) => get<DepositRow[]>('/deposits', { status: clean(status) }),
  settlements: (status: string) => get<EarningRow[]>('/settlements', { status: clean(status) }),
  runSettlement: () => post<{ settled: number }>('/settlements/run'),
  bankAccounts: (status: string) => get<BankAccount[]>('/bank-accounts', { status: clean(status) }),
  reviewBank: (id: number, approve: boolean, note: string) =>
    post<BankAccount>(`/bank-accounts/${id}/review`, { approve, note }),
  withdrawals: (status: string) => get<Withdrawal[]>('/withdrawals', { status: clean(status) }),
  decideWithdrawal: (id: number, decision: string, note: string) =>
    post<Withdrawal>(`/withdrawals/${id}/decision`, { decision, note }),
  refunds: (status: string) => get<Refund[]>('/refunds', { status: clean(status) }),
  executeRefund: (id: number) => post<Refund>(`/refunds/${id}/execute`),
  resolveRefund: (id: number, completed: boolean, note: string) =>
    post<Refund>(`/refunds/${id}/resolution`, { completed, note }),
  disputes: (status: string) => get<PaymentDispute[]>('/disputes', { status: clean(status) }),
  resolveDispute: (id: number, body: Record<string, unknown>) =>
    post<PaymentDispute>(`/disputes/${id}/resolution`, body),
  disputedBookings: () => get<DisputedBooking[]>('/disputed-bookings'),
  resolveBooking: (
    id: number,
    body: { laborCost: number; materialCost: number; inspectionOnly: boolean; note: string },
  ) => post<DisputedBooking[]>(`/disputed-bookings/${id}/resolution`, body),
  policy: () => get<Policy>('/policy'),
  policyHistory: () => get<Policy[]>('/policy/history'),
  changePolicy: (body: Record<string, unknown>) =>
    apiClient.put<Policy>(`${BASE}/policy`, body).then(({ data }) => data),
  audit: (targetType: string, page: number) =>
    get<Page<AuditRow>>('/audit', { targetType: clean(targetType), page, size: 30 }),
};
