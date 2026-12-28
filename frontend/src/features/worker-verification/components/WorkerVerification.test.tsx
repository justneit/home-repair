import { fireEvent, screen, waitFor } from '@testing-library/react';
import { authApi } from '@/features/auth/api/auth-api';
import { authStore } from '@/features/auth/session/auth-store';
import { serviceCategoriesApi } from '@/features/service-categories/api/service-categories-api';
import { workerVerificationApi } from '@/features/worker-verification/api/worker-verification-api';
import type {
  VerificationApplication,
  WorkerVerificationOverview,
} from '@/features/worker-verification/types/verification';
import { apiError, makeAuthResponse, makeUser, renderApp } from '@/test/test-utils';

vi.mock('@/features/auth/api/auth-api', async () =>
  (await import('@/test/mock-auth-api')).mockAuthApiModule(),
);
vi.mock('@/features/worker-verification/api/worker-verification-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockWorkerVerificationApiModule(importOriginal),
);
vi.mock('@/features/service-categories/api/service-categories-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockServiceCategoriesApiModule(importOriginal),
);

const application: VerificationApplication = {
  id: 7,
  status: 'PENDING',
  fullName: 'Nguyen Van A',
  dateOfBirth: '1990-05-20',
  residentialAddress: '12 Nguyễn Trãi, Quận 1',
  yearsOfExperience: 5,
  introduction: 'Tôi có 5 năm kinh nghiệm sửa chữa điện dân dụng.',
  serviceCategories: [{ id: 1, name: 'Điện dân dụng', active: true }],
  serviceAreas: ['Quận 1'],
  documents: [
    {
      id: 11,
      type: 'PROFILE_PHOTO',
      contentType: 'image/png',
      sizeBytes: 2048,
      originalFilename: 'a.png',
    },
    {
      id: 12,
      type: 'ID_CARD_FRONT',
      contentType: 'image/png',
      sizeBytes: 2048,
      originalFilename: 'b.png',
    },
    {
      id: 13,
      type: 'ID_CARD_BACK',
      contentType: 'image/png',
      sizeBytes: 2048,
      originalFilename: 'c.png',
    },
    {
      id: 14,
      type: 'PORTRAIT',
      contentType: 'image/png',
      sizeBytes: 2048,
      originalFilename: 'd.png',
    },
  ],
  submittedAt: '2026-12-04T02:00:00Z',
};

function overview(partial: Partial<WorkerVerificationOverview>): WorkerVerificationOverview {
  return {
    status: 'PENDING',
    canSubmit: false,
    fullName: 'Nguyen Van A',
    currentApplication: application,
    history: [
      {
        id: 1,
        action: 'SUBMITTED',
        fromStatus: 'UNVERIFIED',
        toStatus: 'PENDING',
        createdAt: '2026-12-04T02:00:00Z',
      },
    ],
    ...partial,
  };
}

function signInWorker(status: 'PENDING' | 'APPROVED' | 'REJECTED' | 'REVOKED' | 'UNVERIFIED') {
  vi.mocked(authApi.refresh).mockResolvedValue(
    makeAuthResponse('WORKER', 'access-token', { workerVerificationStatus: status }),
  );
}

describe('worker verification', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(workerVerificationApi.listAreas).mockResolvedValue([]);
    vi.mocked(workerVerificationApi.getRequirements).mockResolvedValue({
      facePhotoRequired: false,
    });
    authStore.reset();
    vi.mocked(authApi.me).mockImplementation(() => new Promise(() => {}));
    vi.mocked(workerVerificationApi.getMyDocument).mockResolvedValue(new Blob(['x']));
    vi.mocked(serviceCategoriesApi.listActive).mockResolvedValue([
      { id: 1, name: 'Điện dân dụng', description: null, active: true, displayOrder: 10 },
      { id: 3, name: 'Sửa chữa máy lạnh', description: null, active: true, displayOrder: 30 },
    ]);
  });

  it('sends a pending worker from /worker to the verification page', async () => {
    signInWorker('PENDING');
    vi.mocked(workerVerificationApi.getMine).mockResolvedValue(overview({}));
    const { router } = renderApp('/worker');

    expect(await screen.findByText('Hồ sơ đang chờ duyệt')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/worker/verification');
    expect(screen.getByText('Chờ duyệt')).toBeInTheDocument();
    expect(screen.getByText('Hồ sơ đã gửi')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Tổng quan' })).not.toBeInTheDocument();
    expect(workerVerificationApi.getProfile).not.toHaveBeenCalled();
  });

  it('follows an approval without a new login', async () => {
    signInWorker('PENDING');
    vi.mocked(workerVerificationApi.getMine).mockResolvedValue(
      overview({ status: 'APPROVED', currentApplication: { ...application, status: 'APPROVED' } }),
    );
    renderApp('/worker/verification');

    expect(await screen.findByText('Hồ sơ đã được duyệt')).toBeInTheDocument();
    await waitFor(() =>
      expect(authStore.getState().user?.workerVerificationStatus).toBe('APPROVED'),
    );
    expect(screen.getByRole('link', { name: /Vào trang dành cho thợ/ })).toHaveAttribute(
      'href',
      '/worker',
    );
  });

  it('shows the rejection reason and resubmits a corrected application', async () => {
    signInWorker('REJECTED');
    const rejected = {
      ...application,
      status: 'REJECTED' as const,
      rejectionReason: 'Ảnh CCCD mặt trước bị mờ',
    };
    vi.mocked(workerVerificationApi.getMine).mockResolvedValue(
      overview({ status: 'REJECTED', canSubmit: true, currentApplication: rejected }),
    );
    vi.mocked(workerVerificationApi.submit).mockResolvedValue(
      overview({ status: 'PENDING', canSubmit: false }),
    );
    renderApp('/worker/verification');

    expect(await screen.findByText('Ảnh CCCD mặt trước bị mờ')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Chỉnh sửa và gửi lại hồ sơ/ }));

    expect(await screen.findByLabelText('Họ và tên (như trên CCCD)')).toHaveValue('Nguyen Van A');
    expect(screen.getAllByText('Giữ ảnh đã gửi trước đó')).toHaveLength(4);
    const front = new File(['new'], 'front.png', { type: 'image/png' });
    fireEvent.change(screen.getByLabelText('CCCD mặt trước'), { target: { files: [front] } });
    fireEvent.click(screen.getByRole('checkbox', { name: /Tôi đồng ý/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Gửi hồ sơ xác minh' }));

    expect(await screen.findByText(/Đã gửi hồ sơ thành công/)).toBeInTheDocument();
    const [payload, files] = vi.mocked(workerVerificationApi.submit).mock.calls[0];
    expect(payload).toMatchObject({
      fullName: 'Nguyen Van A',
      serviceCategoryIds: [1],
      yearsOfExperience: 5,
      serviceAreas: ['Quận 1'],
      identityDocumentConsent: true,
    });
    expect(files.idCardFront).toBe(front);
    expect(files.profilePhoto).toBeNull();
  });

  it('asks for a face photo when the previous application has none', async () => {
    signInWorker('REJECTED');
    vi.mocked(workerVerificationApi.getRequirements).mockResolvedValue({
      facePhotoRequired: true,
    });
    vi.mocked(workerVerificationApi.getMine).mockResolvedValue(
      overview({
        status: 'REJECTED',
        canSubmit: true,
        currentApplication: { ...application, status: 'REJECTED' },
      }),
    );
    renderApp('/worker/verification?edit=1');

    expect(
      await screen.findByRole('group', { name: 'Ảnh khuôn mặt chụp trực tiếp' }),
    ).toBeInTheDocument();
    expect(screen.getByLabelText('CCCD mặt trước')).toBeInTheDocument();
    expect(screen.queryByLabelText('Ảnh chân dung')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('checkbox', { name: /VNPT eKYC/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Gửi hồ sơ xác minh' }));
    expect(await screen.findByText('Vui lòng chụp ảnh khuôn mặt bằng camera')).toBeInTheDocument();
    expect(workerVerificationApi.submit).not.toHaveBeenCalled();
  });

  it('asks for a portrait when no face photo is needed and none was sent', async () => {
    signInWorker('REJECTED');
    vi.mocked(workerVerificationApi.getMine).mockResolvedValue(
      overview({
        status: 'REJECTED',
        canSubmit: true,
        currentApplication: {
          ...application,
          status: 'REJECTED',
          documents: application.documents.filter(({ type }) => type !== 'PORTRAIT'),
        },
      }),
    );
    renderApp('/worker/verification?edit=1');

    expect(await screen.findByLabelText('Ảnh chân dung')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('checkbox', { name: /Tôi đồng ý/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Gửi hồ sơ xác minh' }));
    expect(await screen.findByText('Vui lòng tải lên ảnh chân dung')).toBeInTheDocument();
    expect(workerVerificationApi.submit).not.toHaveBeenCalled();
  });

  it('shows the full form to workers who never submitted an application', async () => {
    signInWorker('UNVERIFIED');
    vi.mocked(workerVerificationApi.getMine).mockResolvedValue(
      overview({ status: 'UNVERIFIED', canSubmit: true, currentApplication: null, history: [] }),
    );
    renderApp('/worker/verification');

    expect(await screen.findByText('Bạn chưa gửi hồ sơ xác minh')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Gửi hồ sơ xác minh' }));
    expect(await screen.findByText('Vui lòng tải lên ảnh CCCD mặt trước')).toBeInTheDocument();
    expect(workerVerificationApi.submit).not.toHaveBeenCalled();
  });

  it('lets an approved worker open /worker and see the profile', async () => {
    signInWorker('APPROVED');
    vi.mocked(workerVerificationApi.getProfile).mockResolvedValue({
      fullName: 'Nguyen Van A',
      verificationStatus: 'APPROVED',
      approvedAt: '2026-12-04T03:00:00Z',
      yearsOfExperience: 5,
      introduction: 'Giới thiệu',
      serviceCategories: [{ id: 1, name: 'Điện dân dụng', active: true }],
      serviceAreas: ['Quận 1'],
      profilePhotoDocumentId: 11,
    });
    const { router } = renderApp('/worker');

    expect(await screen.findByText('Hồ sơ nghề nghiệp')).toBeInTheDocument();
    expect(await screen.findByText('Điện dân dụng')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/worker');
  });

  it('redirects as soon as the backend reports a revoked approval', async () => {
    signInWorker('APPROVED');
    vi.mocked(workerVerificationApi.getProfile).mockRejectedValue(
      apiError(403, 'WORKER_VERIFICATION_REQUIRED'),
    );
    vi.mocked(authApi.me).mockResolvedValue(
      makeUser('WORKER', { workerVerificationStatus: 'REVOKED' }),
    );
    vi.mocked(workerVerificationApi.getMine).mockResolvedValue(
      overview({
        status: 'REVOKED',
        canSubmit: true,
        currentApplication: {
          ...application,
          status: 'REVOKED',
          revocationReason: 'Nhiều khiếu nại',
        },
      }),
    );
    const { router } = renderApp('/worker');

    expect(await screen.findByText('Xác minh đã bị thu hồi')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/worker/verification');
    expect(screen.getByText('Nhiều khiếu nại')).toBeInTheDocument();
  });
});
