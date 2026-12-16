import { fireEvent, screen, waitFor } from '@testing-library/react';
import { authApi } from '@/features/auth/api/auth-api';
import { authStore } from '@/features/auth/session/auth-store';
import { apiError, makeAuthResponse, renderApp } from '@/test/test-utils';
import {
  workerProfileApi,
  type PrivateWorkerProfile,
  type PublicWorkerProfile,
} from './api/worker-profile-api';

vi.mock('@/features/auth/api/auth-api', async () =>
  (await import('@/test/mock-auth-api')).mockAuthApiModule(),
);

const privateProfile: PrivateWorkerProfile = {
  id: 42,
  fullName: 'Trần Văn Thợ',
  email: 'tho@example.com',
  phoneNumber: '0911111111',
  dateOfBirth: '1990-05-20',
  residentialAddress: '12 Nguyễn Trãi',
  verificationStatus: 'APPROVED',
  latestApplicationStatus: 'PENDING',
  availability: 'UNAVAILABLE',
  introduction: 'Tôi chuyên sửa chữa điện dân dụng.',
  yearsOfExperience: 5,
  serviceCategories: [{ id: 1, name: 'Điện dân dụng', active: true }],
  serviceAreas: [],
  profilePhotoDocumentId: null,
  portfolio: [],
};

const publicProfile: PublicWorkerProfile = {
  id: 42,
  displayName: 'Trần Văn Thợ',
  verificationStatus: 'APPROVED',
  availability: 'UNAVAILABLE',
  hasProfilePhoto: false,
  introduction: privateProfile.introduction,
  yearsOfExperience: 5,
  serviceCategories: [{ id: 1, name: 'Điện dân dụng' }],
  serviceAreas: ['Phường Ba Đình, Thành phố Hà Nội'],
  portfolio: [{ id: 3, title: 'Thay đèn', description: 'Lắp đèn phòng khách' }],
};

describe('worker profile management', () => {
  beforeEach(() => {
    authStore.reset();
    vi.mocked(authApi.refresh).mockReset();
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('WORKER'));
    vi.spyOn(workerProfileApi, 'mine').mockResolvedValue(privateProfile);
    vi.spyOn(workerProfileApi, 'provinces').mockResolvedValue([
      { code: '01', name: 'Thành phố Hà Nội' },
    ]);
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('saves an ordinary introduction and toggles availability during an approved revision', async () => {
    const saveIntro = vi
      .spyOn(workerProfileApi, 'updateIntroduction')
      .mockImplementation(async (introduction) => {
        vi.mocked(workerProfileApi.mine).mockResolvedValue({ ...privateProfile, introduction });
      });
    const availability = vi
      .spyOn(workerProfileApi, 'updateAvailability')
      .mockImplementation(async (value) => {
        vi.mocked(workerProfileApi.mine).mockResolvedValue({
          ...privateProfile,
          availability: value,
        });
      });
    renderApp('/worker/profile');

    expect(await screen.findByText('Hồ sơ mới nhất đang chờ duyệt.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Xem hồ sơ công khai' })).toHaveAttribute(
      'href',
      '/workers/42',
    );
    fireEvent.change(screen.getByLabelText('Giới thiệu công khai'), {
      target: { value: 'Nhận sửa điện tại nhà.' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Lưu giới thiệu' }));
    expect(await screen.findByText('Đã lưu giới thiệu.')).toBeInTheDocument();
    expect(saveIntro.mock.calls[0]?.[0]).toBe('Nhận sửa điện tại nhà.');

    const control = screen.getByRole('switch', { name: 'Nhận việc' });
    expect(control).toHaveAttribute('aria-checked', 'false');
    fireEvent.click(control);
    await waitFor(() => expect(control).toHaveAttribute('aria-checked', 'true'));
    expect(availability.mock.calls[0]?.[0]).toBe('AVAILABLE');
  });

  it('allows a pending worker to manage their profile and requires approval to enable availability', async () => {
    vi.mocked(authApi.refresh).mockResolvedValue(
      makeAuthResponse('WORKER', 'access-token', { workerVerificationStatus: 'PENDING' }),
    );
    vi.mocked(workerProfileApi.mine).mockResolvedValue({
      ...privateProfile,
      verificationStatus: 'PENDING',
    });
    const { router } = renderApp('/worker/profile');
    expect(await screen.findByRole('switch', { name: 'Nhận việc' })).toBeDisabled();
    expect(router.state.location.pathname).toBe('/worker/profile');
    expect(screen.queryByRole('link', { name: 'Xem hồ sơ công khai' })).toBeNull();
    expect(screen.getByRole('link', { name: 'Đổi mật khẩu' })).toHaveAttribute(
      'href',
      '/worker/settings',
    );
  });

  it('opens the worker menu and highlights settings after navigation', async () => {
    const { router } = renderApp('/worker/profile');
    const toggle = await screen.findByRole('button', { name: 'Mở menu khu vực thợ' });
    expect(toggle).toHaveAttribute('aria-expanded', 'false');
    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute('aria-expanded', 'true');
    expect(screen.getByRole('link', { name: 'Hồ sơ của tôi' })).toHaveAttribute(
      'aria-current',
      'page',
    );

    fireEvent.click(screen.getByRole('link', { name: 'Cài đặt' }));
    expect(await screen.findByRole('heading', { name: 'Cài đặt' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/worker/settings');
    expect(screen.getByRole('link', { name: 'Cài đặt' })).toHaveAttribute('aria-current', 'page');
    expect(screen.getByRole('button', { name: 'Mở menu khu vực thợ' })).toHaveAttribute(
      'aria-expanded',
      'false',
    );
    expect(screen.getByRole('button', { name: 'Đổi mật khẩu' })).toBeEnabled();
  });

  it('renders approved public information for guests', async () => {
    vi.mocked(authApi.refresh).mockRejectedValue(apiError(401, 'REFRESH_TOKEN_INVALID'));
    vi.spyOn(workerProfileApi, 'public').mockResolvedValue(publicProfile);
    vi.spyOn(workerProfileApi, 'publicPhoto').mockResolvedValue(new Blob(['photo']));
    renderApp('/workers/42');
    expect(
      await screen.findByRole('heading', { name: 'Trần Văn Thợ', level: 1 }),
    ).toBeInTheDocument();
    expect(screen.getByText('Tạm ngừng nhận việc')).toBeInTheDocument();
    expect(screen.getByText('Phường Ba Đình, Thành phố Hà Nội')).toBeInTheDocument();
    expect(screen.getByText('Thay đèn')).toBeInTheDocument();
    expect(screen.getByText(/Homivo chưa xác minh/)).toBeInTheDocument();
    expect(screen.queryByText(privateProfile.email)).toBeNull();
    expect(screen.queryByText(privateProfile.residentialAddress!)).toBeNull();
  });

  it('shows the unavailable state for a nonpublic profile', async () => {
    vi.spyOn(workerProfileApi, 'public').mockRejectedValue(apiError(404, 'NOT_FOUND'));
    renderApp('/workers/42');
    expect(
      await screen.findByText('Hồ sơ này hiện không công khai hoặc không tồn tại.'),
    ).toBeInTheDocument();
  });
});
