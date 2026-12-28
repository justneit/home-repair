import { fireEvent, screen, waitFor } from '@testing-library/react';
import { authApi } from '@/features/auth/api/auth-api';
import { authStore } from '@/features/auth/session/auth-store';
import { serviceCategoriesApi } from '@/features/service-categories/api/service-categories-api';
import { workerVerificationApi } from '@/features/worker-verification/api/worker-verification-api';
import type { AdminApplicationDetail } from '@/features/worker-verification/types/verification';
import { apiError, makeAuthResponse, renderApp } from '@/test/test-utils';

vi.mock('@/features/auth/api/auth-api', async () =>
  (await import('@/test/mock-auth-api')).mockAuthApiModule(),
);
vi.mock('@/features/worker-verification/api/worker-verification-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockWorkerVerificationApiModule(importOriginal),
);
vi.mock('@/features/service-categories/api/service-categories-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockServiceCategoriesApiModule(importOriginal),
);

const detail: AdminApplicationDetail = {
  worker: {
    userId: 3,
    fullName: 'Tran Van Tho',
    email: 'tho@example.com',
    phoneNumber: '0912345678',
    accountStatus: 'ACTIVE',
    verificationStatus: 'PENDING',
    registeredAt: '2026-12-04T02:00:00Z',
  },
  application: {
    id: 7,
    status: 'PENDING',
    fullName: 'Tran Van Tho',
    dateOfBirth: '1990-05-20',
    residentialAddress: '12 Nguyễn Trãi, Quận 1',
    yearsOfExperience: 5,
    introduction: 'Giới thiệu chuyên môn đủ dài để hợp lệ.',
    serviceCategories: [{ id: 1, name: 'Điện dân dụng', active: true }],
    serviceAreas: ['Quận 1'],
    documents: [
      {
        id: 12,
        type: 'ID_CARD_FRONT',
        contentType: 'image/png',
        sizeBytes: 2048,
        originalFilename: 'b.png',
      },
    ],
    submittedAt: '2026-12-04T02:00:00Z',
  },
  ekyc: null,
  current: true,
  allowedActions: ['APPROVE', 'REJECT'],
  applications: [{ id: 7, status: 'PENDING', submittedAt: '2026-12-04T02:00:00Z' }],
  history: [
    {
      id: 1,
      action: 'SUBMITTED',
      fromStatus: 'UNVERIFIED',
      toStatus: 'PENDING',
      actor: { id: 3, fullName: 'Tran Van Tho' },
      createdAt: '2026-12-04T02:00:00Z',
    },
  ],
};

describe('admin worker verification', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    authStore.reset();
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('ADMIN'));
    vi.mocked(serviceCategoriesApi.listAll).mockResolvedValue([
      { id: 1, name: 'Điện dân dụng', description: null, active: true, displayOrder: 10 },
    ]);
    vi.mocked(workerVerificationApi.adminDetail).mockResolvedValue(detail);
    vi.mocked(workerVerificationApi.getAdminDocument).mockResolvedValue(new Blob(['x']));
  });

  it('lists pending applications by default and filters through the URL', async () => {
    vi.mocked(workerVerificationApi.adminSearch).mockResolvedValue({
      items: [
        {
          applicationId: 7,
          userId: 3,
          fullName: 'Tran Van Tho',
          email: 'tho@example.com',
          phoneNumber: '0912345678',
          status: 'PENDING',
          yearsOfExperience: 5,
          serviceCategories: ['Điện dân dụng'],
          submittedAt: '2026-12-04T02:00:00Z',
          reviewedAt: null,
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    });
    const { router } = renderApp('/admin/worker-verifications');

    expect((await screen.findAllByText('Tran Van Tho')).length).toBeGreaterThan(0);
    expect(workerVerificationApi.adminSearch).toHaveBeenCalledWith(
      expect.objectContaining({ status: 'PENDING', page: 0 }),
    );

    fireEvent.change(screen.getByLabelText('Tìm kiếm'), { target: { value: 'tho@' } });
    fireEvent.click(screen.getByRole('button', { name: 'Tìm' }));
    await waitFor(() =>
      expect(workerVerificationApi.adminSearch).toHaveBeenLastCalledWith(
        expect.objectContaining({ q: 'tho@', status: 'PENDING' }),
      ),
    );
    fireEvent.change(screen.getByLabelText('Trạng thái'), { target: { value: 'ALL' } });
    await waitFor(() => expect(router.state.location.search).toContain('status=ALL'));
    expect(vi.mocked(workerVerificationApi.adminSearch).mock.lastCall?.[0].status).toBeUndefined();
  });

  it('requires a reason before rejecting', async () => {
    vi.mocked(workerVerificationApi.reject).mockResolvedValue({
      ...detail,
      application: { ...detail.application, status: 'REJECTED', rejectionReason: 'Ảnh bị mờ quá' },
      allowedActions: [],
    });
    renderApp('/admin/worker-verifications/7');

    fireEvent.click(await screen.findByRole('button', { name: 'Từ chối' }));
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận từ chối' }));
    expect(await screen.findByText('Vui lòng nhập lý do (ít nhất 5 ký tự)')).toBeInTheDocument();
    expect(workerVerificationApi.reject).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText(/Lý do từ chối/), {
      target: { value: 'Ảnh bị mờ quá' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận từ chối' }));

    expect(await screen.findByText(/Đã từ chối hồ sơ/)).toBeInTheDocument();
    expect(workerVerificationApi.reject).toHaveBeenCalledWith(7, 'Ảnh bị mờ quá');
  });

  it('approves after confirmation and reports conflicting decisions', async () => {
    vi.mocked(workerVerificationApi.approve).mockRejectedValueOnce(
      apiError(409, 'VERIFICATION_STATUS_CONFLICT'),
    );
    renderApp('/admin/worker-verifications/7');

    expect(await screen.findByText('Tài khoản')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Duyệt hồ sơ' }));
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận duyệt' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Trạng thái hồ sơ đã thay đổi');
    expect(workerVerificationApi.approve).toHaveBeenCalledWith(7, undefined);
  });

  it('shows a failed identity check and needs an internal reason to approve', async () => {
    const checked: AdminApplicationDetail = {
      ...detail,
      ekyc: {
        status: 'COMPLETED',
        outcome: 'FAIL',
        issues: ['FACE_MISMATCH'],
        simulated: true,
        idNumberLast4: '0001',
        faceSimilarity: 21.3,
        completedAt: '2026-12-04T02:01:00Z',
      },
    };
    vi.mocked(workerVerificationApi.adminDetail).mockResolvedValue(checked);
    vi.mocked(workerVerificationApi.approve).mockResolvedValue({ ...checked, allowedActions: [] });
    renderApp('/admin/worker-verifications/7');

    expect(await screen.findByText('Không đạt')).toBeInTheDocument();
    expect(screen.getByText(/Khuôn mặt chụp trực tiếp không khớp/)).toBeInTheDocument();
    expect(screen.getByText(/Kết quả giả lập/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Duyệt hồ sơ' }));
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận duyệt' }));
    expect(await screen.findByText('Vui lòng nhập lý do (ít nhất 5 ký tự)')).toBeInTheDocument();
    expect(workerVerificationApi.approve).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText(/chỉ quản trị viên thấy/), {
      target: { value: 'Đã gặp trực tiếp' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận duyệt' }));
    await waitFor(() =>
      expect(workerVerificationApi.approve).toHaveBeenCalledWith(7, 'Đã gặp trực tiếp'),
    );
  });

  it('can run a check again that could not be completed', async () => {
    const failed: AdminApplicationDetail = {
      ...detail,
      ekyc: { status: 'FAILED', issues: [], simulated: false },
    };
    vi.mocked(workerVerificationApi.adminDetail).mockResolvedValue(failed);
    vi.mocked(workerVerificationApi.retryEkyc).mockResolvedValue({
      ...failed,
      ekyc: { status: 'QUEUED', issues: [], simulated: false },
    });
    renderApp('/admin/worker-verifications/7');

    fireEvent.click(await screen.findByRole('button', { name: 'Chạy lại kiểm tra' }));
    expect(await screen.findByText(/Đang chờ kiểm tra/)).toBeInTheDocument();
  });

  it('is only available to administrators', async () => {
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('WORKER'));
    const { router } = renderApp('/admin/worker-verifications');

    await waitFor(() => expect(router.state.location.pathname).toBe('/403'));
  });
});
