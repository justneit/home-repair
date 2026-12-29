import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { authApi } from '@/features/auth/api/auth-api';
import { authStore } from '@/features/auth/session/auth-store';
import {
  customerQuotationsApi,
  jobsApi,
  workerQuotationsApi,
} from '@/features/quotations/api/quotations-api';
import type {
  CustomerQuotation,
  JobDetail,
  JobEligibility,
  JobSummary,
  WorkerQuotationDetail,
} from '@/features/quotations/types';
import { serviceRequestsApi } from '@/features/service-requests/api/service-requests-api';
import { addDays, vietnamNow } from '@/features/service-requests/lib/request-form';
import type { ServiceRequestDetail } from '@/features/service-requests/types';
import { apiError, makeAuthResponse, renderApp } from '@/test/test-utils';

vi.mock('@/features/auth/api/auth-api', async () =>
  (await import('@/test/mock-auth-api')).mockAuthApiModule(),
);
vi.mock('@/features/quotations/api/quotations-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockQuotationsApiModule(importOriginal),
);
vi.mock('@/features/service-requests/api/service-requests-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockServiceRequestsApiModule(importOriginal),
);

const plumbing = { id: 2, name: 'Sửa chữa đường nước' };
const schedule = { type: 'FLEXIBLE' as const, preferredDate: null, preferredTime: null };
const future = addDays(vietnamNow().date, 3);

const eligibility: JobEligibility = {
  eligible: true,
  availability: 'AVAILABLE',
  categories: [{ ...plumbing, active: true }],
  serviceAreas: [
    { provinceCode: '01', wardCode: '00004', name: 'Phường Ba Đình, Thành phố Hà Nội' },
  ],
  issues: [],
};

const job: JobSummary = {
  id: 42,
  title: 'Vòi nước bị rò rỉ',
  descriptionPreview: 'Nước nhỏ giọt cả ngày dưới bồn rửa.',
  category: plumbing,
  provinceName: 'Thành phố Hà Nội',
  wardName: 'Phường Ba Đình',
  schedule,
  estimatedBudget: 500_000,
  photoCount: 1,
  videoCount: 1,
  quotationCount: 2,
  myQuotation: null,
  createdAt: '2026-12-04T03:00:00Z',
};

const jobDetail: JobDetail = {
  ...job,
  description: 'Nước nhỏ giọt cả ngày dưới bồn rửa.',
  status: 'OPEN',
  attachments: [{ id: 9, mediaType: 'IMAGE', contentType: 'image/png', sizeBytes: 2048 }],
  hiddenVideoCount: 1,
  canQuote: true,
  quoteBlockedReason: null,
  assignedToMe: false,
  customerContact: null,
  updatedAt: '2026-12-04T03:00:00Z',
};

function workerQuotation(overrides: Partial<WorkerQuotationDetail> = {}): WorkerQuotationDetail {
  return {
    id: 7,
    status: 'SUBMITTED',
    closedReason: null,
    revision: 1,
    editable: true,
    price: {
      laborCost: 300_000,
      materialCost: 100_000,
      inspectionFee: null,
      estimatedTotal: 400_000,
    },
    commission: { rate: 0.1, commissionAmount: 30_000, workerProceeds: 370_000 },
    appointment: { date: future, time: '09:00:00', durationMinutes: 90 },
    approach: 'Thay ron cao su và siết lại đầu nối vòi nước.',
    notes: null,
    withdrawalReason: null,
    request: {
      id: 42,
      title: job.title,
      status: 'OPEN',
      category: plumbing,
      provinceName: job.provinceName,
      wardName: job.wardName,
      schedule,
      estimatedBudget: 500_000,
    },
    customerContact: null,
    events: [
      {
        id: 1,
        action: 'SUBMITTED',
        fromStatus: null,
        toStatus: 'SUBMITTED',
        revision: 1,
        price: {
          laborCost: 300_000,
          materialCost: 100_000,
          inspectionFee: null,
          estimatedTotal: 400_000,
        },
        appointment: { date: future, time: '09:00:00', durationMinutes: 90 },
        note: null,
        createdAt: '2026-12-04T03:00:00Z',
      },
    ],
    submittedAt: '2026-12-04T03:00:00Z',
    updatedAt: '2026-12-04T03:00:00Z',
    withdrawnAt: null,
    acceptedAt: null,
    closedAt: null,
    ...overrides,
  };
}

function received(id: number, name: string, total: number, date: string): CustomerQuotation {
  return {
    id,
    status: 'SUBMITTED',
    closedReason: null,
    revision: 2,
    price: { laborCost: total, materialCost: 0, inspectionFee: 50_000, estimatedTotal: total },
    appointment: { date, time: '08:30:00', durationMinutes: 60 },
    approach: 'Kiểm tra đường ống và thay đoạn ống bị nứt.',
    notes: null,
    worker: {
      profileId: id + 100,
      displayName: name,
      yearsOfExperience: 5,
      verified: true,
      publicProfile: true,
      hasProfilePhoto: false,
      availability: 'AVAILABLE',
    },
    acceptable: true,
    unavailableReason: null,
    submittedAt: '2026-12-04T03:00:00Z',
    updatedAt: '2026-12-04T04:00:00Z',
    acceptedAt: null,
  };
}

function request(overrides: Partial<ServiceRequestDetail> = {}): ServiceRequestDetail {
  return {
    id: 42,
    title: job.title,
    description: jobDetail.description,
    status: 'OPEN',
    editable: false,
    cancellable: true,
    reopenable: false,
    activeQuotationCount: 2,
    assignedWorkerProfileId: null,
    acceptedQuotationId: null,
    assignedAt: null,
    category: plumbing,
    schedule,
    estimatedBudget: 500_000,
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
    events: [],
    cancellationReason: null,
    cancelledAt: null,
    createdAt: '2026-12-04T03:00:00Z',
    updatedAt: '2026-12-04T03:00:00Z',
    ...overrides,
  };
}

describe('job discovery and quotations', () => {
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
    vi.mocked(jobsApi.eligibility).mockResolvedValue(eligibility);
    vi.mocked(workerQuotationsApi.pricing).mockResolvedValue({
      commissionRate: 0.1,
      commissionBase: 'LABOR',
    });
  });

  function asWorker() {
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('WORKER'));
  }

  function asCustomer() {
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('CUSTOMER'));
  }

  it('lists matching jobs with approximate locations and filters them', async () => {
    asWorker();
    vi.mocked(jobsApi.list).mockResolvedValue({
      items: [job],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
    });
    renderApp('/worker/jobs');

    const card = await screen.findByRole('link', { name: /Vòi nước bị rò rỉ/ });
    expect(within(card).getByText('Phường Ba Đình, Thành phố Hà Nội')).toBeInTheDocument();
    expect(within(card).getByText(/Ngân sách 500\.000/)).toBeInTheDocument();
    expect(within(card).getByText('2 báo giá')).toBeInTheDocument();
    expect(card).toHaveAttribute('href', '/worker/jobs/42');
    expect(screen.getByRole('link', { name: 'Báo giá của tôi' })).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Báo giá của tôi'), {
      target: { value: 'NOT_QUOTED' },
    });
    await waitFor(() =>
      expect(jobsApi.list).toHaveBeenLastCalledWith(
        expect.objectContaining({ quoted: 'NOT_QUOTED', sort: 'RECOMMENDED', page: 0 }),
      ),
    );
    fireEvent.change(screen.getByLabelText('Sắp xếp'), { target: { value: 'BUDGET_DESC' } });
    await waitFor(() =>
      expect(jobsApi.list).toHaveBeenLastCalledWith(
        expect.objectContaining({ quoted: 'NOT_QUOTED', sort: 'BUDGET_DESC' }),
      ),
    );
  });

  it('explains why an unavailable worker receives no jobs', async () => {
    asWorker();
    vi.mocked(jobsApi.eligibility).mockResolvedValue({
      ...eligibility,
      eligible: false,
      availability: 'UNAVAILABLE',
      issues: ['UNAVAILABLE'],
    });
    vi.mocked(jobsApi.list).mockResolvedValue({
      items: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
    });
    renderApp('/worker/jobs');

    expect(await screen.findByText('Bạn chưa nhận được việc mới')).toBeInTheDocument();
    expect(screen.getByText(/Bạn đang tạm ngừng nhận việc/)).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Chưa có yêu cầu phù hợp' })).toBeInTheDocument();
  });

  it('submits a quotation with a transparent price and commission preview', async () => {
    asWorker();
    vi.mocked(jobsApi.get).mockResolvedValue(jobDetail);
    vi.mocked(jobsApi.attachment).mockResolvedValue(new Blob(['x'], { type: 'image/png' }));
    vi.mocked(jobsApi.submit).mockResolvedValue(workerQuotation());
    vi.mocked(workerQuotationsApi.get).mockResolvedValue(workerQuotation());
    const { router } = renderApp('/worker/jobs/42');

    expect(await screen.findByText(/tên, số điện thoại và địa chỉ chính xác/)).toBeInTheDocument();
    expect(screen.queryByText('0901234567')).not.toBeInTheDocument();
    expect(screen.getByText(/Khách hàng có đính kèm 1 video/)).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Tiền công (₫)'), { target: { value: '300000' } });
    fireEvent.change(screen.getByLabelText('Vật tư, linh kiện (₫)'), {
      target: { value: '100000' },
    });
    const preview = screen.getByText('Tổng ước tính').closest('dl')!;
    expect(within(preview).getByText(/400\.000/)).toBeInTheDocument();
    expect(within(preview).getByText(/30\.000/)).toBeInTheDocument();
    expect(within(preview).getByText(/370\.000/)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Gửi báo giá' }));
    expect(await screen.findByText(/Mô tả cách xử lý ít nhất 20 ký tự/)).toBeInTheDocument();
    expect(jobsApi.submit).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText('Cách xử lý đề xuất'), {
      target: { value: 'Thay ron cao su và siết lại đầu nối vòi nước.' },
    });
    fireEvent.change(screen.getByLabelText('Ngày'), { target: { value: future } });
    fireEvent.change(screen.getByLabelText('Giờ'), { target: { value: '09:00' } });
    fireEvent.change(screen.getByLabelText('Thời gian thực hiện'), { target: { value: '90' } });
    fireEvent.click(screen.getByRole('button', { name: 'Gửi báo giá' }));

    await waitFor(() => expect(router.state.location.pathname).toBe('/worker/quotations/7'));
    expect(jobsApi.submit).toHaveBeenCalledTimes(1);
    expect(jobsApi.submit).toHaveBeenCalledWith(42, {
      laborCost: 300_000,
      materialCost: 100_000,
      inspectionFee: null,
      approach: 'Thay ron cao su và siết lại đầu nối vòi nước.',
      appointmentDate: future,
      appointmentTime: '09:00',
      estimatedDurationMinutes: 90,
      notes: null,
    });
    expect(await screen.findByText(/Đã gửi báo giá/)).toBeInTheDocument();
  });

  it('edits and withdraws an active quotation', async () => {
    asWorker();
    vi.mocked(workerQuotationsApi.get).mockResolvedValue(workerQuotation());
    vi.mocked(workerQuotationsApi.update).mockResolvedValue(
      workerQuotation({
        revision: 2,
        price: {
          laborCost: 350_000,
          materialCost: 100_000,
          inspectionFee: null,
          estimatedTotal: 450_000,
        },
      }),
    );
    vi.mocked(workerQuotationsApi.withdraw).mockResolvedValue(
      workerQuotation({ status: 'WITHDRAWN', editable: false, withdrawalReason: 'Lịch đã kín' }),
    );
    renderApp('/worker/quotations/7');

    fireEvent.click(await screen.findByRole('button', { name: /Chỉnh sửa/ }));
    expect(screen.getByLabelText('Tiền công (₫)')).toHaveValue('300000');
    fireEvent.change(screen.getByLabelText('Tiền công (₫)'), { target: { value: '350000' } });
    fireEvent.click(screen.getByRole('button', { name: 'Lưu báo giá' }));
    expect(await screen.findByText(/Đã cập nhật báo giá/)).toBeInTheDocument();
    expect(workerQuotationsApi.update).toHaveBeenCalledWith(
      7,
      expect.objectContaining({ laborCost: 350_000, materialCost: 100_000 }),
    );
    expect(screen.getByText(/Phiên bản 2/)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Rút báo giá/ }));
    const dialog = within(await screen.findByRole('dialog', { name: 'Rút báo giá này?' }));
    fireEvent.change(dialog.getByLabelText('Lý do (không bắt buộc)'), {
      target: { value: 'Lịch đã kín' },
    });
    fireEvent.click(dialog.getByRole('button', { name: 'Rút báo giá' }));
    expect(await screen.findByText('Đã rút báo giá.')).toBeInTheDocument();
    expect(workerQuotationsApi.withdraw).toHaveBeenCalledWith(7, 'Lịch đã kín');
    expect(screen.queryByRole('button', { name: /Chỉnh sửa/ })).not.toBeInTheDocument();
  });

  it('shows customer contact only for an accepted quotation, which cannot be changed', async () => {
    asWorker();
    vi.mocked(workerQuotationsApi.get).mockResolvedValue(
      workerQuotation({
        status: 'ACCEPTED',
        editable: false,
        acceptedAt: '2026-12-04T05:00:00Z',
        customerContact: {
          contactName: 'Nguyễn Minh Anh',
          contactPhone: '0901234567',
          streetAddress: '10 Phan Đình Phùng',
          wardName: 'Phường Ba Đình',
          provinceName: 'Thành phố Hà Nội',
          notes: null,
        },
      }),
    );
    renderApp('/worker/quotations/7');

    expect(await screen.findByText(/Khách hàng đã chọn báo giá này/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '0901234567' })).toHaveAttribute(
      'href',
      'tel:0901234567',
    );
    expect(screen.queryByRole('button', { name: /Chỉnh sửa/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Rút báo giá/ })).not.toBeInTheDocument();
  });

  it('lets the customer compare, sort and accept a quotation after confirming', async () => {
    asCustomer();
    vi.mocked(serviceRequestsApi.get).mockResolvedValue(request());
    const cheap = received(1, 'Trần Văn Thợ', 300_000, addDays(future, 2));
    const early = received(2, 'Lê Văn Sửa', 450_000, future);
    vi.mocked(customerQuotationsApi.list).mockResolvedValue([cheap, early]);
    vi.mocked(customerQuotationsApi.accept).mockResolvedValue({
      ...cheap,
      status: 'ACCEPTED',
      acceptable: false,
    });
    renderApp('/customer/requests/42');

    const first = await screen.findByRole('article', { name: 'Báo giá của Trần Văn Thợ' });
    expect(customerQuotationsApi.list).toHaveBeenCalledWith(42, 'RECOMMENDED');
    const picker = screen.getByRole('combobox', { name: 'Sắp xếp' });
    fireEvent.click(picker);
    expect(screen.getByRole('option', { selected: true })).toHaveTextContent('Phù hợp nhất');
    fireEvent.keyDown(picker, { key: 'ArrowDown' });
    fireEvent.keyDown(picker, { key: 'Escape' });
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
    expect(picker).toHaveTextContent('Phù hợp nhất');
    for (const [sort, label] of Object.entries({
      PRICE: 'Giá thấp nhất',
      RATING: 'Đánh giá cao nhất',
      DISTANCE: 'Gần nhất',
      EXPERIENCE: 'Kinh nghiệm nhiều nhất',
    })) {
      fireEvent.click(picker);
      fireEvent.click(screen.getByRole('option', { name: label }));
      await waitFor(() => expect(customerQuotationsApi.list).toHaveBeenLastCalledWith(42, sort));
    }
    expect(within(first).getByText('Giá thấp nhất')).toBeInTheDocument();
    expect(
      within(screen.getByRole('article', { name: 'Báo giá của Lê Văn Sửa' })).getByText(
        'Hẹn sớm nhất',
      ),
    ).toBeInTheDocument();
    expect(screen.getByText(/không cần thanh toán trước hay đặt cọc/i)).toBeInTheDocument();
    expect(screen.getByText(/không thể chỉnh sửa để các thợ báo giá/)).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Chỉnh sửa/ })).not.toBeInTheDocument();
    expect(within(first).getByRole('link', { name: 'Xem hồ sơ thợ' })).toHaveAttribute(
      'href',
      '/workers/101',
    );

    fireEvent.keyDown(picker, { key: 'Enter' });
    fireEvent.keyDown(picker, { key: 'End' });
    fireEvent.keyDown(picker, { key: 'ArrowUp' });
    fireEvent.keyDown(picker, { key: 'Enter' });
    await waitFor(() =>
      expect(customerQuotationsApi.list).toHaveBeenLastCalledWith(42, 'APPOINTMENT'),
    );

    const sorted = await screen.findByRole('article', { name: 'Báo giá của Trần Văn Thợ' });
    fireEvent.click(within(sorted).getByRole('button', { name: /Chọn thợ này/ }));
    const dialog = within(await screen.findByRole('dialog', { name: 'Chọn Trần Văn Thợ?' }));
    expect(dialog.getByText(/Tổng ước tính 300\.000/)).toBeInTheDocument();
    expect(customerQuotationsApi.accept).not.toHaveBeenCalled();
    vi.mocked(serviceRequestsApi.get).mockResolvedValue(
      request({ status: 'ASSIGNED', cancellable: false, activeQuotationCount: 0 }),
    );
    fireEvent.click(dialog.getByRole('button', { name: 'Xác nhận chọn thợ' }));

    expect(await screen.findByText(/Đã chọn Trần Văn Thợ/)).toBeInTheDocument();
    expect(customerQuotationsApi.accept).toHaveBeenCalledWith(42, 1, 2);
    expect(await screen.findByText(/Bạn đã chọn thợ/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Hủy yêu cầu/ })).not.toBeInTheDocument();
  });

  it('tells the customer when a quotation changed before acceptance', async () => {
    asCustomer();
    vi.mocked(serviceRequestsApi.get).mockResolvedValue(request());
    vi.mocked(customerQuotationsApi.list).mockResolvedValue([
      received(1, 'Trần Văn Thợ', 300_000, future),
    ]);
    vi.mocked(customerQuotationsApi.accept).mockRejectedValue(apiError(409, 'QUOTATION_CHANGED'));
    renderApp('/customer/requests/42');

    fireEvent.click(await screen.findByRole('button', { name: /Chọn thợ này/ }));
    const dialog = within(await screen.findByRole('dialog', { name: 'Chọn Trần Văn Thợ?' }));
    fireEvent.click(dialog.getByRole('button', { name: 'Xác nhận chọn thợ' }));
    expect(await dialog.findByText(/Thợ vừa cập nhật báo giá/)).toBeInTheDocument();
    await waitFor(() => expect(customerQuotationsApi.list).toHaveBeenCalledTimes(2));
  });
});
