import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { authApi } from '@/features/auth/api/auth-api';
import { authStore } from '@/features/auth/session/auth-store';
import { customerPaymentsApi, vnpayApi, workerFinanceApi } from '@/features/finance/api';
import { InvoicePanel } from '@/features/finance/components/InvoicePanel';
import { financeError, money, parseAmount } from '@/features/finance/labels';
import type { Invoice, WalletView } from '@/features/finance/types';
import { apiError, makeAuthResponse, renderApp } from '@/test/test-utils';

vi.mock('@/features/auth/api/auth-api', async () =>
  (await import('@/test/mock-auth-api')).mockAuthApiModule(),
);
vi.mock('@/features/finance/api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockFinanceApiModule(importOriginal),
);

function invoice(overrides: Partial<Invoice> = {}): Invoice {
  return {
    id: 7,
    bookingId: 9,
    requestId: 42,
    requestTitle: 'Vòi nước bị rò rỉ',
    status: 'UNPAID',
    paymentMethod: null,
    laborAmount: 300_000,
    materialAmount: 120_000,
    inspectionFeeAmount: 0,
    discountAmount: 0,
    totalAmount: 420_000,
    paidAmount: 0,
    refundedAmount: 0,
    receiptNumber: null,
    issuedAt: '2026-12-10T03:00:00Z',
    paidAt: null,
    earnings: null,
    attempts: [],
    cash: null,
    refunds: [],
    dispute: null,
    actions: ['PAY_ONLINE', 'CHOOSE_CASH', 'OPEN_DISPUTE'],
    providerMode: 'MOCK',
    ...overrides,
  };
}

function wallet(overrides: Partial<WalletView['summary']> = {}): WalletView {
  return {
    summary: {
      walletId: 3,
      status: 'ACTIVE',
      statusReason: null,
      balances: {
        available: 390_000,
        pending: 0,
        deposit: 20_000,
        locked: 0,
        debt: 0,
        reserved: 0,
      },
      standing: {
        capacity: 610_000,
        debtLimit: 200_000,
        overdueDebt: 0,
        nextDebtDue: null,
        withdrawable: 390_000,
        restrictions: [],
      },
      policy: {
        id: 1,
        commissionRate: 0.1,
        debtLimit: 200_000,
        debtRepaymentDays: 7,
        minDeposit: 50_000,
        minWithdrawal: 50_000,
        settlementHours: 24,
        withdrawalFee: 0,
      },
      pendingEarningsCount: 0,
      activeReservations: 0,
      openDebts: 0,
      createdAt: '2026-12-01T00:00:00Z',
      ...overrides,
    },
    bankAccount: {
      id: 1,
      walletId: 3,
      bankName: 'Vietcombank',
      accountNumberMasked: '•••• 6789',
      accountNumber: null,
      accountHolder: 'NGUYEN VAN THO',
      status: 'VERIFIED',
      reviewNote: null,
      reviewedAt: null,
      createdAt: '2026-12-01T00:00:00Z',
      workerName: null,
    },
    deposits: [],
    withdrawals: [],
  };
}

describe('finance labels', () => {
  it('formats integer VND and parses typed amounts', () => {
    expect(money(1_250_000)).toBe('1.250.000 ₫');
    expect(money(-30_000)).toBe('−30.000 ₫');
    expect(money(5_000, true)).toBe('+5.000 ₫');
    expect(parseAmount('1.250.000')).toBe(1_250_000);
    expect(parseAmount('12a')).toBeNaN();
  });

  it('prefers the server field message for finance errors', () => {
    expect(
      financeError(
        apiError(409, 'INSUFFICIENT_BALANCE', { amount: 'Bạn có thể rút tối đa 10.000 ₫.' }),
      ),
    ).toBe('Bạn có thể rút tối đa 10.000 ₫.');
    expect(
      financeError(
        apiError(409, 'WORKER_FINANCIALLY_RESTRICTED', { restrictions: 'DEBT_OVERDUE' }),
      ),
    ).toMatch(/Ví của bạn đang bị hạn chế/);
  });
});

describe('VNPay return page', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    authStore.reset();
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('CUSTOMER'));
  });

  it('shows only the server-verified result, never the redirect parameters', async () => {
    vi.mocked(vnpayApi.returned).mockResolvedValue({
      txnRef: 'HMV123',
      purpose: 'INVOICE',
      bookingId: 9,
      depositId: null,
      amount: 420_000,
      status: 'PENDING',
      signatureValid: false,
      responseCode: null,
      mode: 'MOCK',
    });
    renderApp('/payments/vnpay-return?vnp_TxnRef=HMV123&vnp_ResponseCode=00&vnp_SecureHash=forged');
    expect(await screen.findByText(/Đang chờ xác nhận từ VNPay/)).toBeInTheDocument();
    expect(screen.queryByText(/Giao dịch thành công/)).not.toBeInTheDocument();
    expect(screen.getByText(/Thông tin chuyển hướng không hợp lệ/)).toBeInTheDocument();
    expect(vi.mocked(vnpayApi.returned).mock.calls[0][0]).toContain('vnp_SecureHash=forged');
  });

  it('confirms a verified payment', async () => {
    vi.mocked(vnpayApi.returned).mockResolvedValue({
      txnRef: 'HMV123',
      purpose: 'INVOICE',
      bookingId: 9,
      depositId: null,
      amount: 420_000,
      status: 'SUCCEEDED',
      signatureValid: true,
      responseCode: '00',
      mode: 'SANDBOX',
    });
    renderApp('/payments/vnpay-return?vnp_TxnRef=HMV123&vnp_SecureHash=abc');
    expect(
      await screen.findByText(/Giao dịch thành công và đã được Homivo xác nhận/),
    ).toBeInTheDocument();
    expect(screen.getByText('VNPay Sandbox (thử nghiệm)')).toBeInTheDocument();
  });
});

describe('customer payments', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    authStore.reset();
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('CUSTOMER'));
  });

  it('lists invoices with receipts', async () => {
    vi.mocked(customerPaymentsApi.list).mockResolvedValue([
      {
        invoiceId: 7,
        bookingId: 9,
        requestId: 42,
        requestTitle: 'Vòi nước bị rò rỉ',
        status: 'PAID',
        paymentMethod: 'VNPAY',
        totalAmount: 420_000,
        paidAmount: 420_000,
        refundedAmount: 0,
        receiptNumber: 'HMV-20261210-000007',
        issuedAt: '2026-12-10T03:00:00Z',
        paidAt: '2026-12-10T04:00:00Z',
      },
    ]);
    renderApp('/customer/payments');
    expect(await screen.findAllByText('HMV-20261210-000007')).not.toHaveLength(0);
    expect(screen.getAllByText('Đã thanh toán').length).toBeGreaterThan(0);
  });
});

describe('worker wallet', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    authStore.reset();
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('WORKER'));
    vi.mocked(workerFinanceApi.debts).mockResolvedValue([]);
    vi.mocked(workerFinanceApi.transactions).mockResolvedValue({
      items: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
    });
  });

  it('shows balances and explains restrictions', async () => {
    vi.mocked(workerFinanceApi.wallet).mockResolvedValue(
      wallet({
        standing: {
          capacity: 0,
          debtLimit: 200_000,
          overdueDebt: 30_000,
          nextDebtDue: '2026-12-01T00:00:00Z',
          withdrawable: 0,
          restrictions: ['DEBT_OVERDUE'],
        },
      }),
    );
    renderApp('/worker/wallet');
    expect(await screen.findByRole('heading', { name: 'Ví của tôi' })).toBeInTheDocument();
    expect(screen.getByText('Có công nợ quá hạn')).toBeInTheDocument();
    expect(screen.getByText(/không thể gửi báo giá hoặc nhận việc mới/)).toBeInTheDocument();
  });

  it('requests a withdrawal with an idempotency key and rejects amounts over the limit', async () => {
    vi.mocked(workerFinanceApi.wallet).mockResolvedValue(wallet());
    vi.mocked(workerFinanceApi.withdraw).mockResolvedValue({} as never);
    renderApp('/worker/wallet');
    const input = await screen.findByLabelText('Số tiền rút');
    fireEvent.change(input, { target: { value: '500000' } });
    fireEvent.click(screen.getByRole('button', { name: 'Gửi yêu cầu rút' }));
    expect(await screen.findByText('Tối đa 390.000 ₫.')).toBeInTheDocument();
    expect(workerFinanceApi.withdraw).not.toHaveBeenCalled();

    fireEvent.change(input, { target: { value: '100000' } });
    fireEvent.click(screen.getByRole('button', { name: 'Gửi yêu cầu rút' }));
    await waitFor(() => expect(workerFinanceApi.withdraw).toHaveBeenCalled());
    const [amount, key] = vi.mocked(workerFinanceApi.withdraw).mock.calls[0];
    expect(amount).toBe(100_000);
    expect(key).toMatch(/^[0-9a-f-]{36}$/);
  });
});

describe('invoice panel', () => {
  function renderPanel(side: 'customer' | 'worker') {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    return render(
      <QueryClientProvider client={client}>
        <InvoicePanel bookingId={9} side={side} />
      </QueryClientProvider>,
    );
  }

  beforeEach(() => vi.resetAllMocks());

  it('lets the customer pay online or in cash without showing the commission', async () => {
    vi.mocked(customerPaymentsApi.invoice).mockResolvedValue(invoice());
    renderPanel('customer');
    expect(await screen.findByRole('button', { name: /Thanh toán qua VNPay/ })).toBeInTheDocument();
    expect(screen.getByText('420.000 ₫')).toBeInTheDocument();
    expect(screen.getByText('Cổng mô phỏng – không phải tiền thật')).toBeInTheDocument();
    expect(screen.queryByText(/Phí nền tảng/)).not.toBeInTheDocument();
  });

  it('shows the worker share and confirms the cash amount received', async () => {
    vi.mocked(workerFinanceApi.invoice).mockResolvedValue(
      invoice({
        status: 'PENDING_CASH',
        actions: ['CONFIRM_CASH', 'OPEN_DISPUTE'],
        earnings: {
          commissionRate: 0.1,
          commissionableAmount: 300_000,
          commissionAmount: 30_000,
          workerShare: 390_000,
          commissionReversed: 0,
          earningStatus: null,
          settleAfter: null,
        },
      }),
    );
    vi.mocked(workerFinanceApi.confirmCash).mockResolvedValue(invoice({ status: 'PAID' }));
    renderPanel('worker');
    expect(await screen.findByText(/Phí nền tảng \(10%\)/)).toBeInTheDocument();
    expect(screen.getByText('390.000 ₫')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận đã nhận tiền mặt' }));
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận' }));
    await waitFor(() => expect(workerFinanceApi.confirmCash).toHaveBeenCalledWith(9, 420_000));
  });

  it('requires a meaningful reason before disputing', async () => {
    vi.mocked(customerPaymentsApi.invoice).mockResolvedValue(invoice());
    renderPanel('customer');
    fireEvent.click(await screen.findByRole('button', { name: /Không đồng ý hóa đơn/ }));
    fireEvent.change(screen.getByLabelText('Mô tả vấn đề'), { target: { value: 'ngắn' } });
    fireEvent.click(screen.getByRole('button', { name: 'Gửi khiếu nại' }));
    expect(await screen.findByText('Vui lòng nhập 10–500 ký tự.')).toBeInTheDocument();
    expect(customerPaymentsApi.dispute).not.toHaveBeenCalled();
  });
});
