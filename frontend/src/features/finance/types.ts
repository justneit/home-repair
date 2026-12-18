/** API shapes of the financial system (amounts are integer VND). */

export type InvoiceStatus =
  'UNPAID' | 'PENDING_ONLINE' | 'PENDING_CASH' | 'PAID' | 'DISPUTED' | 'WAIVED';

export type InvoiceAction =
  | 'PAY_ONLINE'
  | 'CHECK_ONLINE'
  | 'RESUME_ONLINE'
  | 'CHOOSE_CASH'
  | 'CONFIRM_CASH'
  | 'CANCEL_CASH'
  | 'OPEN_DISPUTE'
  | 'CONFIRM_REFUND';

export type ProviderMode = 'SANDBOX' | 'MOCK';

export interface WorkerShare {
  commissionRate: number;
  commissionableAmount: number;
  commissionAmount: number;
  workerShare: number;
  commissionReversed: number;
  earningStatus: string | null;
  settleAfter: string | null;
}

export interface PaymentAttempt {
  txnRef: string;
  amount: number;
  status: string;
  mode: ProviderMode;
  createdAt: string;
  expiresAt: string;
  processedAt: string | null;
  failureReason: string | null;
  paymentUrl: string | null;
}

export interface CashPayment {
  id: number;
  status: 'AWAITING' | 'MISMATCH' | 'CONFIRMED' | 'REJECTED' | 'CANCELLED';
  amount: number;
  customerAmount: number | null;
  customerConfirmedAt: string | null;
  workerAmount: number | null;
  workerConfirmedAt: string | null;
  startedAt: string;
  escalatedAt: string | null;
  resolutionNote: string | null;
}

export interface Refund {
  id: number;
  invoiceId: number;
  kind: 'CUSTOMER_REFUND' | 'EXCESS_PAYMENT';
  method: 'VNPAY' | 'CASH';
  amount: number;
  commissionableAmount: number;
  materialAmount: number;
  commissionReversed: number;
  status: 'PENDING' | 'PROCESSING' | 'AWAITING_CONFIRMATION' | 'COMPLETED' | 'FAILED';
  providerConfirmed: boolean;
  reason: string;
  createdAt: string;
  completedAt: string | null;
  workerConfirmedAt: string | null;
  customerConfirmedAt: string | null;
}

export interface PaymentDispute {
  id: number;
  invoiceId: number;
  bookingId: number;
  stage: 'BEFORE_PAYMENT' | 'AFTER_PAYMENT';
  status: 'OPEN' | 'RESOLVED';
  openedByRole: 'CUSTOMER' | 'WORKER';
  reason: string;
  heldAmount: number;
  outcome: string | null;
  resolutionNote: string | null;
  createdAt: string;
  resolvedAt: string | null;
}

export interface Invoice {
  id: number;
  bookingId: number;
  requestId: number;
  requestTitle: string;
  status: InvoiceStatus;
  paymentMethod: 'VNPAY' | 'CASH' | null;
  laborAmount: number;
  materialAmount: number;
  inspectionFeeAmount: number;
  discountAmount: number;
  totalAmount: number;
  paidAmount: number;
  refundedAmount: number;
  receiptNumber: string | null;
  issuedAt: string;
  paidAt: string | null;
  /** Worker views only. */
  earnings: WorkerShare | null;
  attempts: PaymentAttempt[];
  cash: CashPayment | null;
  refunds: Refund[];
  dispute: PaymentDispute | null;
  actions: InvoiceAction[];
  providerMode: ProviderMode;
}

export interface StartedPayment {
  txnRef: string;
  paymentUrl: string;
  mode: ProviderMode;
  expiresAt: string;
}

export interface CustomerPayment {
  invoiceId: number;
  bookingId: number;
  requestId: number;
  requestTitle: string;
  status: InvoiceStatus;
  paymentMethod: 'VNPAY' | 'CASH' | null;
  totalAmount: number;
  paidAmount: number;
  refundedAmount: number;
  receiptNumber: string | null;
  issuedAt: string;
  paidAt: string | null;
}

export interface ReturnStatus {
  txnRef: string;
  purpose: 'INVOICE' | 'DEPOSIT';
  bookingId: number | null;
  depositId: number | null;
  amount: number;
  status: string;
  signatureValid: boolean;
  responseCode: string | null;
  mode: ProviderMode;
}

export type Restriction =
  'WALLET_FROZEN' | 'DEBT_LIMIT_REACHED' | 'DEBT_OVERDUE' | 'INSUFFICIENT_CAPACITY';

export interface Balances {
  available: number;
  pending: number;
  deposit: number;
  locked: number;
  debt: number;
  reserved: number;
}

export interface Standing {
  capacity: number;
  debtLimit: number;
  overdueDebt: number;
  nextDebtDue: string | null;
  withdrawable: number;
  restrictions: Restriction[];
}

export interface PolicyInfo {
  id: number;
  commissionRate: number;
  debtLimit: number;
  debtRepaymentDays: number;
  minDeposit: number;
  minWithdrawal: number;
  settlementHours: number;
  withdrawalFee: number;
}

export interface WalletSummary {
  walletId: number;
  status: 'ACTIVE' | 'FROZEN';
  statusReason: string | null;
  balances: Balances;
  standing: Standing;
  policy: PolicyInfo;
  pendingEarningsCount: number;
  activeReservations: number;
  openDebts: number;
  createdAt: string;
}

export interface BankAccount {
  id: number;
  walletId: number;
  bankName: string;
  accountNumberMasked: string;
  accountNumber: string | null;
  accountHolder: string;
  status: 'PENDING' | 'VERIFIED' | 'REJECTED' | 'REPLACED';
  reviewNote: string | null;
  reviewedAt: string | null;
  createdAt: string;
  workerName: string | null;
}

export interface Deposit {
  id: number;
  amount: number;
  status: string;
  appliedToDebt: number;
  creditedToDeposit: number;
  createdAt: string;
  completedAt: string | null;
  txnRef: string | null;
  paymentUrl: string | null;
  providerMode: ProviderMode | null;
}

export interface StartedDeposit extends StartedPayment {
  depositId: number;
}

export type WithdrawalStatus =
  | 'REQUESTED'
  | 'APPROVED'
  | 'PROCESSING'
  | 'UNCERTAIN'
  | 'PAID'
  | 'REJECTED'
  | 'CANCELLED'
  | 'FAILED';

export interface Withdrawal {
  id: number;
  walletId: number;
  amount: number;
  fee: number;
  netAmount: number;
  status: WithdrawalStatus;
  bankName: string;
  accountNumberMasked: string;
  accountNumber: string | null;
  accountHolder: string;
  payoutReference: string | null;
  note: string | null;
  requestedAt: string;
  decidedAt: string | null;
  processingAt: string | null;
  completedAt: string | null;
  workerName: string | null;
}

export interface WalletView {
  summary: WalletSummary;
  bankAccount: BankAccount | null;
  deposits: Deposit[];
  withdrawals: Withdrawal[];
}

export interface WalletTransaction {
  id: number;
  type: string;
  description: string;
  reason: string | null;
  bookingId: number | null;
  requestId: number | null;
  requestTitle: string | null;
  invoiceId: number | null;
  referenceType: string | null;
  referenceId: number | null;
  available: number;
  pending: number;
  deposit: number;
  locked: number;
  debt: number;
  createdAt: string;
}

export interface Debt {
  id: number;
  kind: string;
  bookingId: number | null;
  invoiceId: number | null;
  originalAmount: number;
  outstandingAmount: number;
  status: string;
  dueAt: string;
  createdAt: string;
  settledAt: string | null;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface MonthIncome {
  month: string;
  jobs: number;
  gross: number;
  commission: number;
  net: number;
  online: number;
  cash: number;
  refunded: number;
}

export interface RecentJob {
  bookingId: number;
  requestTitle: string;
  method: 'VNPAY' | 'CASH' | null;
  total: number;
  commission: number;
  net: number;
  earningStatus: string | null;
  paidAt: string;
}

export interface Earnings {
  from: string;
  to: string;
  jobs: number;
  gross: number;
  commission: number;
  net: number;
  onlineGross: number;
  cashGross: number;
  refunded: number;
  pendingEarnings: number;
  settledEarnings: number;
  months: MonthIncome[];
  recent: RecentJob[];
}
