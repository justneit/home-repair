import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { authApi } from '@/features/auth/api/auth-api';
import { authStore } from '@/features/auth/session/auth-store';
import { customerBookingsApi, workerBookingsApi } from '@/features/bookings/api/bookings-api';
import { vietnamToday } from '@/features/bookings/lib/labels';
import type {
  BookingAdjustment,
  CustomerBooking,
  WorkerBooking,
  WorkerBookingSummary,
} from '@/features/bookings/types';
import { customerQuotationsApi } from '@/features/quotations/api/quotations-api';
import { serviceRequestsApi } from '@/features/service-requests/api/service-requests-api';
import type { ServiceRequestDetail } from '@/features/service-requests/types';
import { apiError, makeAuthResponse, renderApp } from '@/test/test-utils';

vi.mock('@/features/auth/api/auth-api', async () =>
  (await import('@/test/mock-auth-api')).mockAuthApiModule(),
);
vi.mock('@/features/bookings/api/bookings-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockBookingsApiModule(importOriginal),
);
vi.mock('@/features/quotations/api/quotations-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockQuotationsApiModule(importOriginal),
);
vi.mock('@/features/service-requests/api/service-requests-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockServiceRequestsApiModule(importOriginal),
);

const plumbing = { id: 2, name: 'Sửa chữa đường nước' };
const appointment = {
  date: '2026-12-08',
  time: '09:00:00',
  durationMinutes: 90,
  startsAt: '2026-12-08T02:00:00Z',
  endsAt: '2026-12-08T03:30:00Z',
};
const price = { laborCost: 300_000, materialCost: 120_000, inspectionFee: 50_000, total: 420_000 };

function request(overrides: Partial<ServiceRequestDetail> = {}): ServiceRequestDetail {
  return {
    id: 42,
    title: 'Vòi nước bị rò rỉ',
    description: 'Nước nhỏ giọt cả ngày dưới bồn rửa.',
    status: 'ASSIGNED',
    editable: false,
    cancellable: false,
    reopenable: false,
    activeQuotationCount: 0,
    assignedWorkerProfileId: 101,
    acceptedQuotationId: 1,
    assignedAt: '2026-12-05T03:00:00Z',
    category: plumbing,
    schedule: { type: 'FLEXIBLE', preferredDate: null, preferredTime: null },
    estimatedBudget: null,
    address: {
      sourceAddressId: 5,
      contactName: 'Nguyễn Minh Anh',
      contactPhone: '0901234567',
      provinceCode: '01',
      provinceName: 'Thành phố Hà Nội',
      wardCode: '00004',
      wardName: 'Phường Ba Đình',
      streetAddress: '10 Phan Đình Phùng',
      notes: null,
    },
    attachments: [],
    events: [
      {
        id: 1,
        action: 'CREATED',
        fromStatus: null,
        toStatus: 'OPEN',
        note: null,
        createdAt: '2026-12-04T03:00:00Z',
      },
      {
        id: 2,
        action: 'WORKER_ASSIGNED',
        fromStatus: 'OPEN',
        toStatus: 'ASSIGNED',
        note: null,
        createdAt: '2026-12-05T03:00:00Z',
      },
    ],
    cancellationReason: null,
    cancelledAt: null,
    createdAt: '2026-12-04T03:00:00Z',
    updatedAt: '2026-12-05T03:00:00Z',
    ...overrides,
  };
}

const common = {
  id: 9,
  status: 'CONFIRMED' as const,
  appointment,
  price: { ...price, version: 1 },
  quotation: {
    id: 1,
    revision: 2,
    ...price,
    approach: 'Thay ron cao su và siết lại đầu nối.',
    notes: null,
    acceptedAt: '2026-12-05T03:00:00Z',
  },
  settlement: null,
  paymentStatus: 'NOT_DUE' as const,
  closure: null,
  milestones: {
    confirmedAt: '2026-12-05T03:00:00Z',
    departedAt: null,
    arrivedAt: null,
    startedAt: null,
    completionSubmittedAt: null,
    customerConfirmedAt: null,
    closedAt: null,
  },
  adjustments: [],
  reschedules: [],
  reports: [],
  events: [
    {
      id: 1,
      action: 'CREATED' as const,
      fromStatus: null,
      toStatus: 'CONFIRMED' as const,
      note: null,
      actorRole: 'CUSTOMER' as const,
      createdAt: '2026-12-05T03:00:00Z',
    },
  ],
  updatedAt: '2026-12-05T03:00:00Z',
};

function customerBooking(overrides: Partial<CustomerBooking> = {}): CustomerBooking {
  return {
    ...common,
    requestId: 42,
    worker: {
      profile: {
        profileId: 101,
        displayName: 'Trần Văn Thợ',
        yearsOfExperience: 5,
        verified: true,
        publicProfile: true,
        hasProfilePhoto: false,
        availability: 'AVAILABLE',
      },
      phoneNumber: '0912345678',
    },
    actions: ['PROPOSE_RESCHEDULE', 'CANCEL'],
    ...overrides,
  };
}

function workerBooking(overrides: Partial<WorkerBooking> = {}): WorkerBooking {
  return {
    ...common,
    earnings: { commissionRate: 0.1, commissionAmount: 30_000, workerProceeds: 390_000 },
    request: {
      id: 42,
      title: 'Vòi nước bị rò rỉ',
      description: 'Nước nhỏ giọt cả ngày dưới bồn rửa.',
      category: plumbing,
      attachments: [],
    },
    provinceName: 'Thành phố Hà Nội',
    wardName: 'Phường Ba Đình',
    customerContact: {
      contactName: 'Nguyễn Minh Anh',
      contactPhone: '0901234567',
      streetAddress: '10 Phan Đình Phùng',
      wardName: 'Phường Ba Đình',
      provinceName: 'Thành phố Hà Nội',
      notes: null,
    },
    actions: ['DEPART', 'PROPOSE_RESCHEDULE', 'CANCEL'],
    ...overrides,
  };
}

const adjustment: BookingAdjustment = {
  id: 3,
  proposalNumber: 1,
  status: 'PENDING',
  previousLaborCost: 300_000,
  previousMaterialCost: 120_000,
  previousTotal: 420_000,
  laborCost: 450_000,
  materialCost: 250_000,
  total: 700_000,
  reason: 'Ống nước nứt thêm một đoạn trong tường.',
  proposedAt: '2026-12-08T02:30:00Z',
  decidedAt: null,
  decisionNote: null,
};

const summary: WorkerBookingSummary = {
  id: 9,
  requestId: 42,
  title: 'Vòi nước bị rò rỉ',
  category: plumbing,
  status: 'CONFIRMED',
  appointment,
  provinceName: 'Thành phố Hà Nội',
  wardName: 'Phường Ba Đình',
  streetAddress: '10 Phan Đình Phùng',
  contactName: 'Nguyễn Minh Anh',
  total: 420_000,
  estimatedProceeds: 390_000,
  adjustmentPending: false,
  reschedulePending: true,
  closureReason: null,
};

describe('bookings', () => {
  beforeAll(() => {
    HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) {
      this.open = true;
    };
    HTMLDialogElement.prototype.close ??= function (this: HTMLDialogElement) {
      this.open = false;
    };
  });

  beforeEach(() => {
    vi.resetAllMocks();
    authStore.reset();
    vi.mocked(customerQuotationsApi.list).mockResolvedValue([]);
  });

  function asCustomer() {
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('CUSTOMER'));
  }

  function asWorker() {
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('WORKER'));
  }

  it('turns the request page into service tracking once a booking exists', async () => {
    asCustomer();
    vi.mocked(serviceRequestsApi.get).mockResolvedValue(request());
    vi.mocked(customerBookingsApi.listForRequest).mockResolvedValue([customerBooking()]);
    vi.mocked(customerBookingsApi.cancel).mockResolvedValue(
      customerBooking({ status: 'CANCELLED', actions: [] }),
    );
    renderApp('/customer/requests/42');

    expect(await screen.findByRole('heading', { name: 'Theo dõi dịch vụ' })).toBeVisible();
    expect(
      screen.getByText('Lịch hẹn đã được xác nhận. Thợ sẽ đến theo giờ đã hẹn.'),
    ).toBeInTheDocument();
    expect(screen.getByText('09:00 – 10:30')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Gọi thợ: 0912345678/ })).toHaveAttribute(
      'href',
      'tel:0912345678',
    );
    expect(screen.getByText('Giá đã thống nhất')).toBeInTheDocument();
    // Quotations and the original request move into collapsible sections.
    expect(screen.getByText('Báo giá và so sánh thợ').closest('details')).not.toHaveAttribute(
      'open',
    );
    expect(screen.getByText('Chi tiết yêu cầu ban đầu')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Hủy lịch hẹn/ }));
    const dialog = within(await screen.findByRole('dialog', { name: 'Hủy lịch hẹn?' }));
    fireEvent.click(dialog.getByRole('button', { name: 'Hủy lịch hẹn' }));
    expect(dialog.getByText(/ít nhất 5 ký tự/)).toBeInTheDocument();
    expect(customerBookingsApi.cancel).not.toHaveBeenCalled();
    fireEvent.click(dialog.getByRole('button', { name: 'Tôi đã tự sửa được' }));
    fireEvent.click(dialog.getByRole('button', { name: 'Hủy lịch hẹn' }));
    await waitFor(() =>
      expect(customerBookingsApi.cancel).toHaveBeenCalledWith(9, 'Tôi đã tự sửa được'),
    );
    expect(await screen.findByText('Đã hủy lịch hẹn.')).toBeInTheDocument();
  });

  it('asks the customer to approve a price adjustment and to confirm the repair', async () => {
    asCustomer();
    vi.mocked(serviceRequestsApi.get).mockResolvedValue(request({ status: 'IN_PROGRESS' }));
    vi.mocked(customerBookingsApi.listForRequest).mockResolvedValue([
      customerBooking({
        status: 'ARRIVED',
        adjustments: [adjustment],
        actions: ['RESPOND_ADJUSTMENT', 'DECLINE_REPAIR', 'OPEN_DISPUTE'],
      }),
    ]);
    vi.mocked(customerBookingsApi.approveAdjustment).mockResolvedValue(customerBooking());
    renderApp('/customer/requests/42');

    const proposal = await screen.findByRole('heading', { name: 'Thợ đề xuất điều chỉnh giá' });
    expect(proposal).toBeVisible();
    expect(screen.getByText(/\+280\.000/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Đồng ý giá mới/ }));
    const dialog = within(await screen.findByRole('dialog', { name: 'Đồng ý giá mới?' }));
    fireEvent.click(dialog.getByRole('button', { name: 'Đồng ý giá mới' }));
    await waitFor(() => expect(customerBookingsApi.approveAdjustment).toHaveBeenCalledWith(9, 3));
    expect(await screen.findByText('Đã đồng ý giá mới.')).toBeInTheDocument();
  });

  it('lets the customer confirm the completion report', async () => {
    asCustomer();
    vi.mocked(serviceRequestsApi.get).mockResolvedValue(request({ status: 'IN_PROGRESS' }));
    vi.mocked(customerBookingsApi.listForRequest).mockResolvedValue([
      customerBooking({
        status: 'AWAITING_CONFIRMATION',
        reports: [
          {
            id: 5,
            status: 'SUBMITTED',
            workSummary: 'Đã thay ron và siết lại đầu nối, chạy thử không còn rò rỉ.',
            notes: null,
            warrantyInfo: 'Bảo hành 3 tháng.',
            ...price,
            total: 420_000,
            photos: [{ id: 11, phase: 'AFTER', contentType: 'image/jpeg' }],
            submittedAt: '2026-12-08T03:30:00Z',
            reviewedAt: null,
            customerFeedback: null,
          },
        ],
        actions: ['CONFIRM_COMPLETION', 'REPORT_ISSUE', 'OPEN_DISPUTE'],
      }),
    ]);
    vi.mocked(customerBookingsApi.photo).mockResolvedValue(new Blob(['jpg']));
    vi.mocked(customerBookingsApi.confirmCompletion).mockResolvedValue(customerBooking());
    renderApp('/customer/requests/42');

    expect(await screen.findByText('Bảo hành 3 tháng.')).toBeInTheDocument();
    await waitFor(() => expect(customerBookingsApi.photo).toHaveBeenCalledWith(9, 11));
    fireEvent.click(screen.getByRole('button', { name: /Xác nhận hoàn thành/ }));
    const dialog = within(await screen.findByRole('dialog', { name: 'Xác nhận hoàn thành?' }));
    expect(dialog.getByText(/420\.000/)).toBeInTheDocument();
    fireEvent.click(dialog.getByRole('button', { name: 'Xác nhận hoàn thành' }));
    await waitFor(() => expect(customerBookingsApi.confirmCompletion).toHaveBeenCalledWith(9));
    expect(await screen.findByText(/Dịch vụ đang chờ thanh toán/)).toBeInTheDocument();
  });

  it('lets the customer reopen a request after the worker cancelled', async () => {
    asCustomer();
    vi.mocked(serviceRequestsApi.get).mockResolvedValue(
      request({ status: 'WORKER_CANCELLED', reopenable: true, cancellable: true }),
    );
    vi.mocked(customerBookingsApi.listForRequest).mockResolvedValue([
      customerBooking({
        status: 'CANCELLED',
        actions: [],
        closure: {
          reason: 'WORKER_CANCELLED',
          note: 'Tôi bị ốm',
          closedBy: 'WORKER',
          closedAt: '2026-12-06T03:00:00Z',
        },
      }),
    ]);
    vi.mocked(serviceRequestsApi.reopen).mockResolvedValue(
      request({ status: 'OPEN', reopenable: false, cancellable: true }),
    );
    renderApp('/customer/requests/42');

    expect(await screen.findByText(/Thợ đã hủy lịch hẹn trước khi thực hiện/)).toBeVisible();
    expect(await screen.findByText(/Thông tin liên hệ không còn hiển thị/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Mở lại yêu cầu/ }));
    const dialog = within(await screen.findByRole('dialog', { name: 'Mở lại yêu cầu?' }));
    fireEvent.click(dialog.getByRole('button', { name: 'Mở lại yêu cầu' }));
    await waitFor(() => expect(serviceRequestsApi.reopen).toHaveBeenCalledWith(42));
    expect(await screen.findByText(/Đã mở lại yêu cầu/)).toBeInTheDocument();
  });

  it('shows the worker schedule as a list and a month calendar', async () => {
    asWorker();
    vi.mocked(workerBookingsApi.overview).mockResolvedValue({
      upcoming: 1,
      active: 0,
      history: 3,
      today: 0,
    });
    vi.mocked(workerBookingsApi.list).mockResolvedValue({
      items: [summary],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    });
    const { router } = renderApp('/worker/bookings');

    const card = await screen.findByRole('link', { name: /Vòi nước bị rò rỉ/ });
    expect(card).toHaveAttribute('href', '/worker/bookings/9');
    expect(within(card).getByText('Đề xuất đổi lịch')).toBeInTheDocument();
    expect(within(card).getByText(/Nhận ước tính 390\.000/)).toBeInTheDocument();
    expect(workerBookingsApi.list).toHaveBeenCalledWith({
      scope: 'UPCOMING',
      status: undefined,
      q: '',
      page: 0,
      size: 20,
    });

    fireEvent.click(screen.getByRole('button', { name: 'Lịch sử' }));
    await waitFor(() =>
      expect(workerBookingsApi.list).toHaveBeenLastCalledWith(
        expect.objectContaining({ scope: 'HISTORY' }),
      ),
    );

    fireEvent.click(screen.getByRole('button', { name: /Lịch tháng/ }));
    const month = vietnamToday().slice(0, 7);
    await waitFor(() =>
      expect(workerBookingsApi.list).toHaveBeenLastCalledWith(
        expect.objectContaining({ scope: 'ALL', from: `${month}-01`, size: 100 }),
      ),
    );
    expect(router.state.location.search).toContain('view=calendar');
    fireEvent.click(screen.getByRole('button', { name: 'Tháng sau' }));
    await waitFor(() => expect(router.state.location.search).toContain('month='));
  });

  it('requires the six digits shared by the customer before starting work', async () => {
    asWorker();
    vi.mocked(workerBookingsApi.get).mockResolvedValue(
      workerBooking({
        status: 'ON_THE_WAY',
        actions: ['ARRIVE'],
        codeExpiresAt: new Date(Date.now() + 900000).toISOString(),
      }),
    );
    vi.mocked(workerBookingsApi.arrive).mockResolvedValue(
      workerBooking({ status: 'ARRIVED', actions: ['START_WORK'] }),
    );
    renderApp('/worker/bookings/9');
    const input = await screen.findByLabelText(/Mã xác nhận đến nơi từ khách/);
    const confirm = screen.getByRole('button', { name: 'Xác nhận mã đến nơi' });
    expect(confirm).toBeDisabled();
    fireEvent.change(input, { target: { value: '123456' } });
    fireEvent.click(confirm);
    expect(await screen.findByRole('button', { name: 'Bắt đầu sửa chữa' })).toBeEnabled();
    expect(workerBookingsApi.arrive).toHaveBeenCalledWith(9, '123456');
  });

  it('gives the worker one primary action per status', async () => {
    asWorker();
    vi.mocked(workerBookingsApi.get).mockResolvedValue(workerBooking());
    vi.mocked(workerBookingsApi.depart).mockResolvedValue(
      workerBooking({ status: 'ON_THE_WAY', actions: ['ARRIVE'] }),
    );
    vi.mocked(workerBookingsApi.arrive).mockResolvedValue(
      workerBooking({
        status: 'ARRIVED',
        actions: ['START_WORK', 'PROPOSE_ADJUSTMENT', 'TERMINATE'],
      }),
    );
    vi.mocked(workerBookingsApi.start).mockRejectedValue(
      apiError(409, 'BOOKING_ADJUSTMENT_PENDING'),
    );
    renderApp('/worker/bookings/9');

    expect(await screen.findByText('Liên hệ khách hàng')).toBeInTheDocument();
    expect(screen.getByText(/Bạn nhận ước tính/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Bắt đầu di chuyển/ }));
    await waitFor(() => expect(workerBookingsApi.depart).toHaveBeenCalledWith(9));
    fireEvent.click(await screen.findByRole('button', { name: /Đã đến nơi/ }));
    await waitFor(() => expect(workerBookingsApi.arrive).toHaveBeenCalledWith(9));

    fireEvent.click(await screen.findByRole('button', { name: /Bắt đầu sửa chữa/ }));
    const dialog = within(await screen.findByRole('dialog', { name: 'Bắt đầu sửa chữa?' }));
    fireEvent.click(dialog.getByRole('button', { name: 'Bắt đầu sửa chữa' }));
    expect(await dialog.findByText(/đề xuất điều chỉnh giá chờ khách hàng/)).toBeInTheDocument();
  });

  it('opens integrated navigation on departure and confirms arrival manually', async () => {
    asWorker();
    const destination = { latitude: 21.031, longitude: 105.849 };
    vi.mocked(workerBookingsApi.get).mockResolvedValue(workerBooking({ destination }));
    vi.mocked(workerBookingsApi.depart).mockResolvedValue(
      workerBooking({ destination, status: 'ON_THE_WAY', actions: ['ARRIVE'] }),
    );
    vi.mocked(workerBookingsApi.arrive).mockResolvedValue(
      workerBooking({ destination, status: 'ARRIVED', actions: ['START_WORK'] }),
    );
    renderApp('/worker/bookings/9');
    fireEvent.click(await screen.findByRole('button', { name: 'Bắt đầu di chuyển' }));
    const navigation = within(
      await screen.findByRole('dialog', { name: 'Dẫn đường đến điểm hẹn' }),
    );
    expect(await navigation.findByTitle('Điểm hẹn')).toBeInTheDocument();
    expect(navigation.getByRole('button', { name: 'Sao chép địa chỉ' })).toBeEnabled();
    expect(workerBookingsApi.arrive).not.toHaveBeenCalled();
    fireEvent.click(navigation.getByRole('button', { name: 'Chi tiết lịch hẹn' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Mở dẫn đường' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Xác nhận đã đến nơi' }));
    expect(await screen.findByRole('button', { name: 'Bắt đầu sửa chữa' })).toBeEnabled();
    expect(workerBookingsApi.arrive).toHaveBeenCalledExactlyOnceWith(9);
    expect(
      screen.queryByRole('dialog', { name: 'Dẫn đường đến điểm hẹn' }),
    ).not.toBeInTheDocument();
  });

  it('validates and sends a price adjustment', async () => {
    asWorker();
    vi.mocked(workerBookingsApi.get).mockResolvedValue(
      workerBooking({
        status: 'ARRIVED',
        actions: ['START_WORK', 'PROPOSE_ADJUSTMENT', 'TERMINATE'],
      }),
    );
    vi.mocked(workerBookingsApi.proposeAdjustment).mockResolvedValue(
      workerBooking({
        status: 'ARRIVED',
        adjustments: [adjustment],
        actions: ['WITHDRAW_ADJUSTMENT'],
      }),
    );
    renderApp('/worker/bookings/9');

    fireEvent.click(await screen.findByRole('button', { name: /Đề xuất điều chỉnh giá/ }));
    const form = within(screen.getByRole('form', { name: 'Đề xuất điều chỉnh giá' }));
    fireEvent.click(form.getByRole('button', { name: 'Gửi đề xuất cho khách' }));
    expect(form.getByText('Giá đề xuất trùng với giá đang áp dụng.')).toBeInTheDocument();
    fireEvent.change(form.getByLabelText('Tiền công mới (₫)'), { target: { value: '450000' } });
    fireEvent.change(form.getByLabelText('Vật tư, linh kiện mới (₫)'), {
      target: { value: '250000' },
    });
    fireEvent.change(form.getByLabelText('Lý do điều chỉnh'), {
      target: { value: 'Ống nước nứt thêm một đoạn trong tường.' },
    });
    expect(form.getByText(/Tổng mới/)).toHaveTextContent('700.000');
    fireEvent.click(form.getByRole('button', { name: 'Gửi đề xuất cho khách' }));
    expect(form.getByText('Cần ảnh hiện trạng khi tăng giá.')).toBeInTheDocument();
    const evidence = new File(['png'], 'photo.png', { type: 'image/png' });
    fireEvent.change(form.getByLabelText(/Ảnh hiện trạng/), { target: { files: [evidence] } });
    fireEvent.click(form.getByRole('button', { name: 'Gửi đề xuất cho khách' }));
    await waitFor(() =>
      expect(workerBookingsApi.proposeAdjustment).toHaveBeenCalledWith(9, {
        evidence,
        laborCost: 450_000,
        materialCost: 250_000,
        reason: 'Ống nước nứt thêm một đoạn trong tường.',
      }),
    );
    expect(await screen.findByText(/Đang chờ khách hàng duyệt giá mới/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Bắt đầu sửa chữa/ })).not.toBeInTheDocument();
  });

  it('submits the completion report with photos after confirming', async () => {
    asWorker();
    vi.mocked(workerBookingsApi.get).mockResolvedValue(
      workerBooking({
        status: 'IN_PROGRESS',
        actions: ['SUBMIT_COMPLETION', 'PROPOSE_ADJUSTMENT'],
      }),
    );
    vi.mocked(workerBookingsApi.submitCompletion).mockResolvedValue(
      workerBooking({ status: 'AWAITING_CONFIRMATION', actions: [] }),
    );
    renderApp('/worker/bookings/9');

    fireEvent.click(await screen.findByRole('button', { name: /Gửi kết quả sửa chữa/ }));
    const form = within(screen.getByRole('form', { name: 'Gửi kết quả sửa chữa' }));
    fireEvent.click(form.getByRole('button', { name: 'Gửi kết quả' }));
    expect(form.getByText(/Mô tả công việc đã làm/)).toBeInTheDocument();
    fireEvent.change(form.getByLabelText('Công việc đã thực hiện'), {
      target: { value: 'Đã thay ron và siết lại đầu nối, chạy thử không còn rò rỉ.' },
    });
    const photo = new File(['jpg'], 'sau.jpg', { type: 'image/jpeg' });
    fireEvent.change(form.getByLabelText(/ảnh sau khi sửa/), {
      target: { files: [photo] },
    });
    expect(form.getByText('sau.jpg')).toBeInTheDocument();
    fireEvent.click(form.getByRole('button', { name: 'Gửi kết quả' }));
    const dialog = within(
      await screen.findByRole('dialog', { name: 'Gửi kết quả cho khách hàng?' }),
    );
    fireEvent.click(dialog.getByRole('button', { name: 'Gửi kết quả' }));
    await waitFor(() =>
      expect(workerBookingsApi.submitCompletion).toHaveBeenCalledWith(
        9,
        {
          workSummary: 'Đã thay ron và siết lại đầu nối, chạy thử không còn rò rỉ.',
          notes: null,
          warrantyInfo: null,
        },
        [],
        [photo],
      ),
    );
    expect(await screen.findByText(/Chờ khách hàng xác nhận hoàn thành/)).toBeInTheDocument();
  });
});
