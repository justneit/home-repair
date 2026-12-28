import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { authApi } from '@/features/auth/api/auth-api';
import { authStore } from '@/features/auth/session/auth-store';
import { customerApi, type Address } from '@/features/customer/api/customer-api';
import { customerQuotationsApi } from '@/features/quotations/api/quotations-api';
import { serviceCategoriesApi } from '@/features/service-categories/api/service-categories-api';
import { serviceRequestsApi } from '@/features/service-requests/api/service-requests-api';
import { clearDraft, loadDraft } from '@/features/service-requests/lib/draft';
import type { ServiceRequestDetail } from '@/features/service-requests/types';
import { apiError, makeAuthResponse, renderApp } from '@/test/test-utils';

vi.mock('@/features/auth/api/auth-api', async () =>
  (await import('@/test/mock-auth-api')).mockAuthApiModule(),
);
vi.mock('@/features/service-categories/api/service-categories-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockServiceCategoriesApiModule(importOriginal),
);
vi.mock('@/features/service-requests/api/service-requests-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockServiceRequestsApiModule(importOriginal),
);
vi.mock('@/features/quotations/api/quotations-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockQuotationsApiModule(importOriginal),
);

const plumbing = {
  id: 2,
  name: 'Sửa chữa đường nước',
  description: null,
  active: true,
  displayOrder: 20,
};
const electric = { ...plumbing, id: 1, name: 'Điện dân dụng', displayOrder: 10 };

const homeAddress: Address = {
  id: 5,
  label: 'HOME',
  contactName: 'Nguyễn Minh Anh',
  contactPhone: '0901234567',
  provinceCode: '01',
  provinceName: 'Thành phố Hà Nội',
  wardCode: '00004',
  wardName: 'Phường Ba Đình',
  streetAddress: '10 Phan Đình Phùng',
  notes: null,
  isDefault: true,
};

function detail(overrides: Partial<ServiceRequestDetail> = {}): ServiceRequestDetail {
  return {
    id: 42,
    title: 'Vòi nước bị rò rỉ',
    description: 'Vòi nước bị rò rỉ. Nước nhỏ giọt cả ngày dưới bồn rửa.',
    status: 'OPEN',
    editable: true,
    cancellable: true,
    reopenable: false,
    activeQuotationCount: 0,
    assignedWorkerProfileId: null,
    acceptedQuotationId: null,
    assignedAt: null,
    category: { id: plumbing.id, name: plumbing.name },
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
    attachments: [
      {
        id: 9,
        mediaType: 'IMAGE',
        contentType: 'image/png',
        originalFilename: 'voi-nuoc.png',
        sizeBytes: 2048,
      },
    ],
    events: [
      {
        id: 1,
        action: 'CREATED',
        fromStatus: null,
        toStatus: 'OPEN',
        note: null,
        createdAt: '2026-12-04T03:00:00Z',
      },
    ],
    cancellationReason: null,
    cancelledAt: null,
    createdAt: '2026-12-04T03:00:00Z',
    updatedAt: '2026-12-04T03:00:00Z',
    ...overrides,
  };
}

function signedIn() {
  vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('CUSTOMER'));
}

async function fillNeeds() {
  fireEvent.click(await screen.findByRole('button', { name: 'Vòi nước bị rò rỉ' }));
  const description = screen.getByLabelText('Mô tả vấn đề');
  expect(description).toHaveValue('Vòi nước bị rò rỉ. ');
  expect(screen.getByLabelText('Tiêu đề yêu cầu')).toHaveValue('Vòi nước bị rò rỉ');
  fireEvent.change(description, {
    target: { value: 'Vòi nước bị rò rỉ. Nước nhỏ giọt cả ngày dưới bồn rửa.' },
  });
}

describe('service requests', () => {
  beforeAll(() => {
    // jsdom has no modal dialog support.
    HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) {
      this.open = true;
    };
    HTMLDialogElement.prototype.close ??= function (this: HTMLDialogElement) {
      this.open = false;
    };
  });

  beforeEach(() => {
    vi.resetAllMocks();
    vi.restoreAllMocks();
    authStore.reset();
    clearDraft();
    vi.mocked(authApi.refresh).mockRejectedValue(apiError(401, 'UNAUTHORIZED'));
    vi.mocked(serviceCategoriesApi.listActive).mockResolvedValue([electric, plumbing]);
    vi.spyOn(customerApi, 'listAddresses').mockResolvedValue([homeAddress]);
    vi.mocked(customerQuotationsApi.list).mockResolvedValue([]);
  });

  it('keeps a guest draft through sign-in and publishes it once', async () => {
    const { router } = renderApp('/customer/requests/new?category=2');
    expect(await screen.findByRole('radio', { name: plumbing.name })).toBeChecked();

    fireEvent.click(screen.getByRole('button', { name: /Tiếp tục/ }));
    expect(await screen.findByText(/Hãy mô tả thêm một chút/)).toBeInTheDocument();
    await fillNeeds();
    fireEvent.click(screen.getByRole('button', { name: /Tiếp tục/ }));
    const prompt = within(await screen.findByRole('region', { name: /Đăng nhập để tiếp tục/ }));
    await waitFor(() =>
      expect(loadDraft()).toMatchObject({ step: 1, values: { categoryId: '2' } }),
    );

    vi.mocked(authApi.login).mockResolvedValue(makeAuthResponse('CUSTOMER'));
    expect(prompt.getByRole('link', { name: 'Tạo tài khoản' })).toHaveAttribute(
      'href',
      '/register?role=customer',
    );
    fireEvent.click(prompt.getByRole('link', { name: 'Đăng nhập' }));
    fireEvent.change(await screen.findByLabelText('Email'), {
      target: { value: 'user@example.com' },
    });
    fireEvent.change(screen.getByLabelText('Mật khẩu'), { target: { value: 'Password123' } });
    fireEvent.click(screen.getByRole('button', { name: 'Đăng nhập' }));

    // Back on the form at step 2 with the default address preselected.
    expect(await screen.findByRole('heading', { name: /Bước 2\/3/ })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/customer/requests/new');
    expect(await screen.findByRole('radio', { name: /10 Phan Đình Phùng/ })).toBeChecked();
    fireEvent.click(screen.getByRole('radio', { name: /Càng sớm càng tốt/ }));
    fireEvent.click(screen.getByRole('button', { name: /Tiếp tục/ }));

    expect(await screen.findByRole('heading', { name: /Bước 3\/3/ })).toBeInTheDocument();
    expect(screen.getByText('Càng sớm càng tốt')).toBeInTheDocument();
    expect(screen.getByText(/10 Phan Đình Phùng, Phường Ba Đình/)).toBeInTheDocument();

    let resolve: (value: ServiceRequestDetail) => void = () => {};
    vi.mocked(serviceRequestsApi.create).mockReturnValue(
      new Promise((done) => {
        resolve = done;
      }),
    );
    const submit = screen.getByRole('button', { name: 'Đăng yêu cầu' });
    fireEvent.click(submit);
    fireEvent.click(submit);
    expect(await screen.findByRole('button', { name: /Đang đăng yêu cầu/ })).toBeDisabled();
    resolve(detail());

    expect(await screen.findByRole('heading', { name: 'Đã đăng yêu cầu sửa chữa' })).toBeVisible();
    expect(screen.getByRole('link', { name: 'Theo dõi yêu cầu' })).toHaveAttribute(
      'href',
      '/customer/requests/42',
    );
    expect(serviceRequestsApi.create).toHaveBeenCalledTimes(1);
    const [payload, files] = vi.mocked(serviceRequestsApi.create).mock.calls[0];
    expect(payload).toMatchObject({
      categoryId: 2,
      title: 'Vòi nước bị rò rỉ',
      addressId: 5,
      scheduleType: 'ASAP',
      preferredDate: null,
      estimatedBudget: null,
    });
    expect(payload.clientRequestId).toMatch(/^[0-9a-f-]{36}$/u);
    expect(files).toEqual([]);
    expect(loadDraft()).toBeNull();
  });

  it('keeps the draft and links to an active duplicate', async () => {
    signedIn();
    renderApp('/customer/requests/new?category=2');
    await fillNeeds();
    fireEvent.click(screen.getByRole('button', { name: /Tiếp tục/ }));
    expect(await screen.findByRole('radio', { name: /10 Phan Đình Phùng/ })).toBeChecked();
    fireEvent.click(screen.getByRole('button', { name: /Tiếp tục/ }));
    vi.mocked(serviceRequestsApi.create).mockRejectedValue(
      apiError(409, 'SERVICE_REQUEST_DUPLICATE', { existingRequestId: '42' }),
    );
    fireEvent.click(await screen.findByRole('button', { name: 'Đăng yêu cầu' }));
    expect(await screen.findByRole('link', { name: /Xem yêu cầu đã đăng/ })).toHaveAttribute(
      'href',
      '/customer/requests/42',
    );
    expect(loadDraft()).not.toBeNull();
  });

  it('returns to the step of a field the server rejected', async () => {
    signedIn();
    renderApp('/customer/requests/new?category=2');
    await fillNeeds();
    fireEvent.click(screen.getByRole('button', { name: /Tiếp tục/ }));
    expect(await screen.findByRole('radio', { name: /10 Phan Đình Phùng/ })).toBeChecked();
    fireEvent.click(screen.getByText('Tùy chọn thêm'));
    fireEvent.click(screen.getByRole('button', { name: /500\.000/ }));
    fireEvent.click(screen.getByRole('button', { name: /Tiếp tục/ }));
    expect(await screen.findByText(/500\.000.*\(tham khảo\)/)).toBeInTheDocument();

    vi.mocked(serviceRequestsApi.create).mockRejectedValue(
      apiError(400, 'VALIDATION_ERROR', { addressId: 'Địa chỉ không tồn tại.' }),
    );
    fireEvent.click(screen.getByRole('button', { name: 'Đăng yêu cầu' }));
    expect(await screen.findByText('Địa chỉ không tồn tại.')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: /Bước 2\/3/ })).toBeInTheDocument();
    expect(vi.mocked(serviceRequestsApi.create).mock.calls[0][0].estimatedBudget).toBe(500000);
  });

  it('rejects unsupported and excess attachments in the browser', async () => {
    renderApp('/customer/requests/new');
    const input = await screen.findByLabelText('Thêm ảnh hoặc video');
    const pdf = new File(['%PDF'], 'hoa-don.pdf', { type: 'application/pdf' });
    const clip = (name: string) => new File(['x'], name, { type: 'video/mp4' });
    fireEvent.change(input, { target: { files: [pdf, clip('a.mp4'), clip('b.mp4')] } });
    expect(screen.getByRole('alert')).toHaveTextContent('Mỗi yêu cầu chỉ đính kèm 1 video.');
    expect(screen.getByText('a.mp4')).toBeInTheDocument();
    expect(screen.queryByText('b.mp4')).not.toBeInTheDocument();
    expect(screen.queryByText('hoa-don.pdf')).not.toBeInTheDocument();
  });

  it('lists requests with search, status filter and pagination', async () => {
    signedIn();
    vi.mocked(serviceRequestsApi.list).mockResolvedValue({
      items: [
        {
          id: 42,
          title: 'Vòi nước bị rò rỉ',
          status: 'OPEN',
          category: { id: 2, name: plumbing.name },
          provinceName: 'Thành phố Hà Nội',
          wardName: 'Phường Ba Đình',
          schedule: { type: 'ASAP', preferredDate: null, preferredTime: null },
          estimatedBudget: null,
          attachmentCount: 2,
          activeQuotationCount: 0,
          progress: null,
          createdAt: '2026-12-04T03:00:00Z',
        },
      ],
      page: 0,
      size: 10,
      totalElements: 11,
      totalPages: 2,
    });
    const { router } = renderApp('/customer/requests');
    const item = await screen.findByRole('link', { name: /Vòi nước bị rò rỉ/ });
    expect(item).toHaveAttribute('href', '/customer/requests/42');
    expect(within(item).getByText('Đang nhận báo giá')).toBeInTheDocument();
    expect(within(item).getByText('2 tệp')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Đã kết thúc' }));
    fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'vòi' } });
    fireEvent.click(screen.getByRole('button', { name: 'Tìm kiếm' }));
    await waitFor(() =>
      expect(serviceRequestsApi.list).toHaveBeenLastCalledWith({
        status: ['COMPLETED', 'CANCELLED', 'TERMINATED', 'EXPIRED'],
        q: 'vòi',
        page: 0,
        size: 10,
      }),
    );
    fireEvent.click(await screen.findByRole('button', { name: 'Trang sau' }));
    await waitFor(() =>
      expect(router.state.location.search).toBe('?status=closed&q=v%C3%B2i&page=2'),
    );
  });

  it('shows details and cancels with a reason while keeping the history', async () => {
    signedIn();
    vi.mocked(serviceRequestsApi.get).mockResolvedValue(detail());
    vi.mocked(serviceRequestsApi.attachment).mockResolvedValue(new Blob(['png']));
    renderApp('/customer/requests/42');
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Vòi nước bị rò rỉ' }),
    ).toBeVisible();
    expect(screen.getByText('Nguyễn Minh Anh · 0901234567')).toBeInTheDocument();
    expect(screen.getByText('Linh hoạt')).toBeInTheDocument();
    expect(screen.getByText('Chưa đặt')).toBeInTheDocument();
    expect(await screen.findByText('voi-nuoc.png')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Hủy yêu cầu' }));
    const dialog = within(await screen.findByRole('dialog', { name: 'Hủy yêu cầu này?' }));
    fireEvent.click(dialog.getByRole('button', { name: 'Hủy yêu cầu' }));
    expect(dialog.getByText(/Vui lòng cho biết lý do hủy/)).toBeInTheDocument();
    expect(serviceRequestsApi.cancel).not.toHaveBeenCalled();

    vi.mocked(serviceRequestsApi.cancel).mockResolvedValue(
      detail({
        status: 'CANCELLED',
        editable: false,
        cancellable: false,
        cancellationReason: 'Tôi đã tự sửa được',
        cancelledAt: '2026-12-04T04:00:00Z',
        events: [
          ...detail().events,
          {
            id: 2,
            action: 'CANCELLED',
            fromStatus: 'OPEN',
            toStatus: 'CANCELLED',
            note: 'Tôi đã tự sửa được',
            createdAt: '2026-12-04T04:00:00Z',
          },
        ],
      }),
    );
    fireEvent.click(dialog.getByRole('button', { name: 'Tôi đã tự sửa được' }));
    fireEvent.click(dialog.getByRole('button', { name: 'Hủy yêu cầu' }));
    expect(await screen.findByText('Đã hủy yêu cầu.')).toBeInTheDocument();
    expect(serviceRequestsApi.cancel).toHaveBeenCalledWith(42, 'Tôi đã tự sửa được');
    expect(screen.getAllByText('Đã hủy').length).toBeGreaterThan(0);
    expect(screen.getAllByText(/Lý do: Tôi đã tự sửa được/).length).toBe(2);
    expect(screen.queryByRole('link', { name: /Chỉnh sửa/ })).not.toBeInTheDocument();
  });

  it('edits an open request, keeping its address and removing an attachment', async () => {
    signedIn();
    vi.mocked(serviceRequestsApi.get).mockResolvedValue(detail());
    vi.mocked(serviceRequestsApi.update).mockResolvedValue(detail({ title: 'Vòi nước rỉ nặng' }));
    const { router } = renderApp('/customer/requests/42/edit');
    const title = await screen.findByLabelText('Tiêu đề yêu cầu');
    expect(title).toHaveValue('Vòi nước bị rò rỉ');
    fireEvent.change(title, { target: { value: 'Vòi nước rỉ nặng' } });
    fireEvent.click(screen.getByRole('button', { name: 'Xóa voi-nuoc.png' }));
    expect(screen.getByText('Sẽ bị xóa khi lưu')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Tiếp tục/ }));
    expect(
      await screen.findByRole('radio', { name: /Giữ địa chỉ hiện tại của yêu cầu/ }),
    ).toBeChecked();
    fireEvent.click(screen.getByRole('button', { name: /Tiếp tục/ }));
    fireEvent.click(await screen.findByRole('button', { name: 'Lưu thay đổi' }));

    await waitFor(() => expect(router.state.location.pathname).toBe('/customer/requests/42'));
    expect(serviceRequestsApi.update).toHaveBeenCalledWith(
      42,
      expect.objectContaining({
        title: 'Vòi nước rỉ nặng',
        addressId: null,
        removedAttachmentIds: [9],
      }),
      [],
    );
    expect(await screen.findByText('Đã cập nhật yêu cầu.')).toBeInTheDocument();
  });

  it('does not offer editing for cancelled or foreign requests', async () => {
    signedIn();
    vi.mocked(serviceRequestsApi.get)
      .mockResolvedValueOnce(detail({ status: 'CANCELLED', editable: false, cancellable: false }))
      .mockRejectedValueOnce(apiError(404, 'NOT_FOUND'));
    renderApp('/customer/requests/42/edit');
    expect(await screen.findByText('Yêu cầu này không còn chỉnh sửa được.')).toBeInTheDocument();

    renderApp('/customer/requests/77');
    expect(await screen.findByRole('heading', { name: 'Không tìm thấy yêu cầu' })).toBeVisible();
  });

  it('asks guests to sign in for request management pages', async () => {
    const { router } = renderApp('/customer/requests/42');
    expect(await screen.findByRole('heading', { name: 'Đăng nhập' })).toBeInTheDocument();
    expect(router.state.location.state).toEqual({ from: '/customer/requests/42' });
  });
});
