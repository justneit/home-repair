import type {
  BankAccount,
  CustomerPayment,
  Debt,
  Earnings,
  Invoice,
  Page,
  ReturnStatus,
  StartedDeposit,
  StartedPayment,
  WalletTransaction,
  WalletView,
  Withdrawal,
} from '@/features/finance/types';
import { apiClient } from '@/services/api-client';

/** Every finance query lives under ['finance'] so the realtime "finance" signal refreshes it. */
export const financeKeys = {
  all: ['finance'] as const,
  customerInvoice: (bookingId: number) => ['finance', 'invoice', 'c', bookingId] as const,
  workerInvoice: (bookingId: number) => ['finance', 'invoice', 'w', bookingId] as const,
  customerPayments: ['finance', 'customer-payments'] as const,
  wallet: ['finance', 'wallet'] as const,
  transactions: (params: TransactionFilter) =>
    ['finance', 'wallet', 'transactions', params] as const,
  debts: ['finance', 'wallet', 'debts'] as const,
  earnings: (from: string, to: string) => ['finance', 'earnings', from, to] as const,
  payment: (txnRef: string) => ['finance', 'payment', txnRef] as const,
  admin: ['finance', 'admin'] as const,
};

export interface TransactionFilter {
  type?: string;
  from?: string;
  to?: string;
  page: number;
  size?: number;
}

const CUSTOMER = '/v1/customer';
const WORKER = '/v1/worker';
const VNPAY = '/v1/payments/vnpay';

async function get<T>(url: string, params?: object) {
  return (await apiClient.get<T>(url, { params })).data;
}

async function post<T>(url: string, body?: unknown, headers?: Record<string, string>) {
  return (await apiClient.post<T>(url, body, { headers })).data;
}

export const customerPaymentsApi = {
  invoice: (bookingId: number) => get<Invoice>(`${CUSTOMER}/bookings/${bookingId}/invoice`),
  list: () => get<CustomerPayment[]>(`${CUSTOMER}/payments`),
  payOnline: (bookingId: number) =>
    post<StartedPayment>(`${CUSTOMER}/bookings/${bookingId}/payments/vnpay`),
  check: (bookingId: number) => post<Invoice>(`${CUSTOMER}/bookings/${bookingId}/payments/check`),
  chooseCash: (bookingId: number) =>
    post<Invoice>(`${CUSTOMER}/bookings/${bookingId}/payments/cash`),
  confirmCash: (bookingId: number, amount: number) =>
    post<Invoice>(`${CUSTOMER}/bookings/${bookingId}/payments/cash/confirm`, { amount }),
  cancelCash: (bookingId: number) =>
    post<Invoice>(`${CUSTOMER}/bookings/${bookingId}/payments/cash/cancel`),
  dispute: (bookingId: number, reason: string) =>
    post<Invoice>(`${CUSTOMER}/bookings/${bookingId}/payments/dispute`, { reason }),
  confirmRefund: (bookingId: number, refundId: number) =>
    post<Invoice>(`${CUSTOMER}/bookings/${bookingId}/refunds/${refundId}/confirm`),
};

export const workerFinanceApi = {
  invoice: (bookingId: number) => get<Invoice>(`${WORKER}/bookings/${bookingId}/invoice`),
  confirmCash: (bookingId: number, amount: number) =>
    post<Invoice>(`${WORKER}/bookings/${bookingId}/payments/cash/confirm`, { amount }),
  dispute: (bookingId: number, reason: string) =>
    post<Invoice>(`${WORKER}/bookings/${bookingId}/payments/dispute`, { reason }),
  confirmRefund: (bookingId: number, refundId: number) =>
    post<Invoice>(`${WORKER}/bookings/${bookingId}/refunds/${refundId}/confirm`),
  wallet: () => get<WalletView>(`${WORKER}/wallet`),
  transactions: ({ type, from, to, page, size = 20 }: TransactionFilter) =>
    get<Page<WalletTransaction>>(`${WORKER}/wallet/transactions`, {
      type: type || undefined,
      from: from || undefined,
      to: to || undefined,
      page,
      size,
    }),
  debts: () => get<Debt[]>(`${WORKER}/wallet/debts`),
  deposit: (amount: number) => post<StartedDeposit>(`${WORKER}/wallet/deposits`, { amount }),
  saveBankAccount: (body: { bankName: string; accountNumber: string; accountHolder: string }) =>
    apiClient.put<BankAccount>(`${WORKER}/wallet/bank-account`, body).then(({ data }) => data),
  withdraw: (amount: number, idempotencyKey: string) =>
    post<Withdrawal>(
      `${WORKER}/wallet/withdrawals`,
      { amount },
      {
        'Idempotency-Key': idempotencyKey,
      },
    ),
  cancelWithdrawal: (id: number) => post<Withdrawal>(`${WORKER}/wallet/withdrawals/${id}/cancel`),
  earnings: (from: string, to: string) => get<Earnings>(`${WORKER}/earnings`, { from, to }),
};

export const vnpayApi = {
  /** Forwards the browser's return query string; the server decides the result. */
  returned: (query: string) => get<ReturnStatus>(`${VNPAY}/return?${query}`),
  status: (txnRef: string) => get<ReturnStatus>(`${VNPAY}/transactions/${txnRef}`),
  completeMock: (txnRef: string, outcome: 'SUCCESS' | 'FAILED' | 'CANCELLED', deliverIpn = true) =>
    post<Record<string, string>>(`${VNPAY}/mock/${txnRef}/complete`, { outcome, deliverIpn }),
};

/** A key for one withdrawal attempt, reused if the same request is retried. */
export function newIdempotencyKey() {
  return crypto.randomUUID();
}
