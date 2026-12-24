import { fireEvent, screen, waitFor } from '@testing-library/react';
import { authApi } from '@/features/auth/api/auth-api';
import { customerApi } from '@/features/customer/api/customer-api';
import { serviceCategoriesApi } from '@/features/service-categories/api/service-categories-api';
import { authStore } from '@/features/auth/session/auth-store';
import { workerVerificationApi } from '@/features/worker-verification/api/worker-verification-api';
import { apiError, makeAuthResponse, makeUser, renderApp } from '@/test/test-utils';

vi.mock('@/features/service-categories/api/service-categories-api', async (importOriginal) => {
  const module = await (
    await import('@/test/mock-feature-apis')
  ).mockServiceCategoriesApiModule(importOriginal);
  return module;
});
vi.mock('@/features/auth/api/auth-api', async () =>
  (await import('@/test/mock-auth-api')).mockAuthApiModule(),
);
vi.mock('@/features/worker-verification/api/worker-verification-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockWorkerVerificationApiModule(importOriginal),
);

describe('route guards and session lifecycle', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(serviceCategoriesApi.listActive).mockResolvedValue([]);
    authStore.reset();
    vi.mocked(authApi.me).mockImplementation(() => new Promise(() => {}));
    vi.mocked(workerVerificationApi.getProfile).mockImplementation(() => new Promise(() => {}));
  });

  it('renders nothing protected until session restoration finishes', async () => {
    let resolveRefresh!: (value: ReturnType<typeof makeAuthResponse>) => void;
    vi.mocked(authApi.refresh).mockReturnValue(
      new Promise((resolve) => (resolveRefresh = resolve)),
    );
    renderApp('/customer/profile');

    expect(screen.getByRole('status')).toHaveTextContent('Đang tải...');
    expect(screen.queryByRole('heading', { name: 'Hồ sơ cá nhân' })).not.toBeInTheDocument();

    resolveRefresh(makeAuthResponse('CUSTOMER'));
    expect(await screen.findByRole('heading', { name: 'Hồ sơ cá nhân' })).toBeInTheDocument();
  });

  it('restores the session from the refresh cookie after a page reload', async () => {
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('WORKER', 'restored-token'));
    renderApp('/worker');

    expect(await screen.findByText('Xin chào, Nguyen Van A!')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Tổng quan' })).toHaveAttribute('aria-current', 'page');
    expect(authStore.getAccessToken()).toBe('restored-token');
    expect(authApi.refresh).toHaveBeenCalledTimes(1);
  });

  it('sends unauthenticated users to the login page', async () => {
    vi.mocked(authApi.refresh).mockRejectedValue(apiError(401, 'REFRESH_TOKEN_INVALID'));
    const { router } = renderApp('/admin');

    expect(await screen.findByRole('heading', { name: 'Đăng nhập' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/login');
  });

  it.each([
    ['CUSTOMER', '/worker'],
    ['CUSTOMER', '/admin'],
    ['WORKER', '/customer/profile'],
    ['ADMIN', '/customer/requests'],
    ['ADMIN', '/worker'],
  ] as const)('sends a %s trying to open %s to /403', async (role, path) => {
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse(role));
    const { router } = renderApp(path);

    expect(
      await screen.findByRole('heading', { name: 'Bạn không có quyền truy cập trang này' }),
    ).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/403');
  });

  it.each(['/login', '/register', '/become-worker'])(
    'redirects signed-in users away from %s',
    async (path) => {
      vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('ADMIN'));
      const { router } = renderApp(path);

      expect(
        await screen.findByRole('heading', { name: 'Bảng điều khiển quản trị' }),
      ).toBeInTheDocument();
      expect(router.state.location.pathname).toBe('/admin');
    },
  );

  it('shows the current user loaded from /auth/me', async () => {
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('CUSTOMER'));
    vi.mocked(authApi.me).mockResolvedValue(makeUser('CUSTOMER', { fullName: 'Le Van C' }));
    renderApp('/customer/profile');

    expect(await screen.findByDisplayValue('Le Van C')).toBeInTheDocument();
  });

  it('preserves the password-change notice and return path when the guard signs the customer out', async () => {
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('CUSTOMER'));
    const changePassword = vi.spyOn(customerApi, 'changePassword').mockResolvedValue(undefined);
    const { router } = renderApp('/customer/settings');

    fireEvent.change(await screen.findByLabelText('Mật khẩu hiện tại'), {
      target: { value: 'OldPassword1' },
    });
    fireEvent.change(screen.getByLabelText('Mật khẩu mới', { exact: true }), {
      target: { value: 'NewPassword1' },
    });
    fireEvent.change(screen.getByLabelText('Xác nhận mật khẩu mới'), {
      target: { value: 'NewPassword1' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Đổi mật khẩu' }));

    expect(
      await screen.findByText('Đã đổi mật khẩu. Vui lòng đăng nhập lại bằng mật khẩu mới.'),
    ).toBeInTheDocument();
    expect(router.state.location.state).toMatchObject({ from: '/customer/settings' });
    expect(changePassword).toHaveBeenCalledTimes(1);
    changePassword.mockRestore();
  });

  it('logs out from the customer profile and returns to the guest marketplace', async () => {
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('CUSTOMER'));
    vi.mocked(authApi.me).mockResolvedValue(makeUser('CUSTOMER'));
    vi.mocked(authApi.logout).mockResolvedValue(undefined);
    const { router, queryClient } = renderApp('/customer/profile');
    const menu = await screen.findByRole('button', { name: 'Tài khoản của Nguyen Van A' });
    await waitFor(() => expect(queryClient.getQueryData(['auth', 'me'])).toBeDefined());

    fireEvent.click(menu);
    fireEvent.click(screen.getByRole('button', { name: 'Đăng xuất' }));

    expect(await screen.findByRole('heading', { name: /Nhà có vấn đề/ })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/');
    expect(authApi.logout).toHaveBeenCalledTimes(1);
    expect(authStore.getState()).toEqual({ status: 'unauthenticated', user: null });
    expect(authStore.getAccessToken()).toBeNull();
    expect(queryClient.getQueryData(['auth', 'me'])).toBeUndefined();
  });

  it('redirects the legacy customer route to the marketplace', async () => {
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('CUSTOMER'));
    const { router } = renderApp('/customer');
    expect(await screen.findByRole('heading', { name: /Nhà có vấn đề/ })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/');
  });

  it('clears the local session even if the logout request fails', async () => {
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('WORKER'));
    vi.mocked(authApi.logout).mockRejectedValue(new Error('network down'));
    renderApp('/worker');
    await screen.findByText('Xin chào, Nguyen Van A!');

    fireEvent.click(screen.getByRole('button', { name: 'Đăng xuất' }));

    expect(await screen.findByRole('heading', { name: 'Đăng nhập' })).toBeInTheDocument();
    expect(authStore.getState().status).toBe('unauthenticated');
  });

  it('shows the not-found page for unknown routes', async () => {
    vi.mocked(authApi.refresh).mockRejectedValue(apiError(401, 'REFRESH_TOKEN_INVALID'));
    renderApp('/does-not-exist');

    expect(
      await screen.findByRole('heading', { name: 'Không tìm thấy trang' }),
    ).toBeInTheDocument();
  });
});
