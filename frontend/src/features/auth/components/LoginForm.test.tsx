import { fireEvent, screen, waitFor } from '@testing-library/react';
import { authApi } from '@/features/auth/api/auth-api';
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

function fillAndSubmit(email: string, password: string) {
  fireEvent.change(screen.getByLabelText('Email'), { target: { value: email } });
  fireEvent.change(screen.getByLabelText('Mật khẩu'), { target: { value: password } });
  fireEvent.click(screen.getByRole('button', { name: 'Đăng nhập' }));
}

describe('LoginForm', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(serviceCategoriesApi.listActive).mockResolvedValue([]);
    authStore.reset();
    vi.mocked(authApi.refresh).mockRejectedValue(apiError(401, 'REFRESH_TOKEN_INVALID'));
    vi.mocked(authApi.me).mockImplementation(() => new Promise(() => {}));
    vi.mocked(workerVerificationApi.getProfile).mockImplementation(() => new Promise(() => {}));
  });

  it('validates required fields and email format before calling the API', async () => {
    renderApp('/login');
    fireEvent.click(await screen.findByRole('button', { name: 'Đăng nhập' }));

    expect(await screen.findByText('Vui lòng nhập email')).toBeInTheDocument();
    expect(screen.getByText('Vui lòng nhập mật khẩu')).toBeInTheDocument();
    expect(screen.getByLabelText('Email')).toHaveAttribute('aria-invalid', 'true');

    fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'not-an-email' } });
    fireEvent.click(screen.getByRole('button', { name: 'Đăng nhập' }));
    expect(await screen.findByText('Email không hợp lệ')).toBeInTheDocument();
    expect(authApi.login).not.toHaveBeenCalled();
  });

  it('shows a Vietnamese error message when login fails', async () => {
    vi.mocked(authApi.login).mockRejectedValue(apiError(401, 'INVALID_CREDENTIALS'));
    renderApp('/login');
    await screen.findByRole('heading', { name: 'Đăng nhập' });

    fillAndSubmit('user@example.com', 'WrongPassword1');

    expect(await screen.findByRole('alert')).toHaveTextContent('Email hoặc mật khẩu không đúng.');
    expect(authStore.getState().status).toBe('unauthenticated');
  });

  it('shows the suspended-account message', async () => {
    vi.mocked(authApi.login).mockRejectedValue(apiError(403, 'ACCOUNT_SUSPENDED'));
    renderApp('/login');
    await screen.findByRole('heading', { name: 'Đăng nhập' });

    fillAndSubmit('user@example.com', 'ExamplePassword123');

    expect(await screen.findByRole('alert')).toHaveTextContent('đã bị tạm khóa');
  });

  it.each([
    ['CUSTOMER', '/'],
    ['WORKER', '/worker'],
    ['ADMIN', '/admin'],
  ] as const)('redirects a %s to %s after login', async (role, path) => {
    vi.mocked(authApi.login).mockResolvedValue(makeAuthResponse(role));
    const { router } = renderApp('/login');
    await screen.findByRole('heading', { name: 'Đăng nhập' });

    fillAndSubmit(' User@Example.com ', 'ExamplePassword123');

    if (role === 'CUSTOMER') {
      expect(
        await screen.findByRole('button', { name: 'Tài khoản của Nguyen Van A' }),
      ).toBeInTheDocument();
    } else if (role === 'ADMIN') {
      expect(
        await screen.findByRole('heading', { name: 'Bảng điều khiển quản trị' }),
      ).toBeInTheDocument();
    } else {
      expect(await screen.findByText('Xin chào, Nguyen Van A!')).toBeInTheDocument();
    }
    expect(router.state.location.pathname).toBe(path);
    expect(authApi.login).toHaveBeenCalledWith({
      email: 'User@Example.com',
      password: 'ExamplePassword123',
    });
  });

  it('sends a pending worker directly to verification', async () => {
    vi.mocked(authApi.login).mockResolvedValue(
      makeAuthResponse('WORKER', 'access-token', {
        workerVerificationStatus: 'PENDING',
      }),
    );
    vi.mocked(workerVerificationApi.getMine).mockImplementation(() => new Promise(() => {}));
    const { router } = renderApp('/login');
    await screen.findByRole('heading', { name: 'Đăng nhập' });

    fillAndSubmit('user@example.com', 'ExamplePassword123');

    expect(await screen.findByRole('heading', { name: 'Hồ sơ xác minh thợ' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/worker/verification');
    expect(screen.queryByRole('link', { name: 'Tổng quan' })).not.toBeInTheDocument();
  });

  it('returns to the originally requested page of the same role', async () => {
    vi.mocked(authApi.login).mockResolvedValue(makeAuthResponse('CUSTOMER'));
    const { router } = renderApp('/customer/requests?tab=orders#details');
    await screen.findByRole('heading', { name: 'Đăng nhập' });

    fillAndSubmit('user@example.com', 'ExamplePassword123');

    await screen.findByRole('heading', { name: 'Yêu cầu sửa chữa' });
    expect(router.state.location.pathname).toBe('/customer/requests');
    expect(router.state.location.search).toBe('?tab=orders');
    expect(router.state.location.hash).toBe('#details');
  });

  it('ignores a requested page that belongs to another role', async () => {
    vi.mocked(authApi.login).mockResolvedValue(makeAuthResponse('CUSTOMER'));
    const { router } = renderApp('/admin');
    await screen.findByRole('heading', { name: 'Đăng nhập' });

    fillAndSubmit('user@example.com', 'ExamplePassword123');

    await screen.findByRole('button', { name: 'Tài khoản của Nguyen Van A' });
    expect(router.state.location.pathname).toBe('/');
  });

  it('prevents duplicate submissions while logging in', async () => {
    vi.mocked(authApi.login).mockImplementation(() => new Promise(() => {}));
    renderApp('/login');
    await screen.findByRole('heading', { name: 'Đăng nhập' });

    fillAndSubmit('user@example.com', 'ExamplePassword123');
    const button = await screen.findByRole('button', { name: /Đang đăng nhập/ });
    expect(button).toBeDisabled();
    fireEvent.submit(button.closest('form')!);

    await waitFor(() => expect(authApi.login).toHaveBeenCalledTimes(1));
  });

  it('toggles password visibility', async () => {
    renderApp('/login');
    const password = await screen.findByLabelText('Mật khẩu');
    expect(password).toHaveAttribute('type', 'password');

    fireEvent.click(screen.getByRole('button', { name: 'Hiện mật khẩu' }));

    expect(password).toHaveAttribute('type', 'text');
    expect(screen.getByRole('button', { name: 'Ẩn mật khẩu' })).toBeInTheDocument();
  });

  it('keeps the user signed in state out of web storage', async () => {
    vi.mocked(authApi.login).mockResolvedValue(makeAuthResponse('WORKER', 'secret-access-token'));
    renderApp('/login');
    await screen.findByRole('heading', { name: 'Đăng nhập' });

    fillAndSubmit('user@example.com', 'ExamplePassword123');
    await screen.findByText('Xin chào, Nguyen Van A!');

    expect(authStore.getState().user).toEqual(makeUser('WORKER'));
    expect(JSON.stringify({ ...localStorage })).not.toContain('secret-access-token');
    expect(JSON.stringify({ ...sessionStorage })).not.toContain('secret-access-token');
  });
});
