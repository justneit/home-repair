import { fireEvent, screen, waitFor } from '@testing-library/react';
import { authApi } from '@/features/auth/api/auth-api';
import { serviceCategoriesApi } from '@/features/service-categories/api/service-categories-api';
import { authStore } from '@/features/auth/session/auth-store';
import { apiError, makeAuthResponse, renderApp } from '@/test/test-utils';

vi.mock('@/features/service-categories/api/service-categories-api', async (importOriginal) => {
  const module = await (
    await import('@/test/mock-feature-apis')
  ).mockServiceCategoriesApiModule(importOriginal);
  return module;
});
vi.mock('@/features/auth/api/auth-api', async () =>
  (await import('@/test/mock-auth-api')).mockAuthApiModule(),
);
// Stand-in for Google's button: clicking it "returns" an ID token.
vi.mock('@/features/auth/lib/google-identity', () => ({
  renderGoogleButton: vi.fn(
    async (
      element: HTMLElement,
      _clientId: string,
      _text: string,
      onCredential: (c: string) => void,
    ) => {
      const button = document.createElement('button');
      button.type = 'button';
      button.textContent = 'Google';
      button.onclick = () => onCredential('google-id-token');
      element.replaceChildren(button);
    },
  ),
}));

describe('GoogleSignIn', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(serviceCategoriesApi.listActive).mockResolvedValue([]);
    authStore.reset();
    vi.stubEnv('VITE_GOOGLE_CLIENT_ID', 'client.apps.googleusercontent.com');
    vi.mocked(authApi.refresh).mockRejectedValue(apiError(401, 'REFRESH_TOKEN_INVALID'));
    vi.mocked(authApi.me).mockImplementation(() => new Promise(() => {}));
  });

  afterEach(() => vi.unstubAllEnvs());

  it('is hidden when no Google client ID is configured', async () => {
    vi.stubEnv('VITE_GOOGLE_CLIENT_ID', '');
    renderApp('/login');

    await screen.findByRole('heading', { name: 'Đăng nhập' });
    expect(screen.queryByText('hoặc')).not.toBeInTheDocument();
  });

  it('signs in an existing customer', async () => {
    vi.mocked(authApi.googleLogin).mockResolvedValue({
      result: 'SIGNED_IN',
      auth: makeAuthResponse('CUSTOMER', 'google-session'),
    });
    const { router } = renderApp('/login');

    fireEvent.click(await screen.findByRole('button', { name: 'Google' }));

    await waitFor(() => expect(router.state.location.pathname).toBe('/'));
    expect(authApi.googleLogin).toHaveBeenCalledWith('google-id-token', expect.anything());
    expect(authStore.getAccessToken()).toBe('google-session');
  });

  it('completes registration with a phone number for a new Google user', async () => {
    vi.mocked(authApi.googleLogin).mockResolvedValue({
      result: 'REGISTRATION_REQUIRED',
      email: 'lan@gmail.com',
      fullName: 'Tran Thi Lan',
    });
    vi.mocked(authApi.googleRegister)
      .mockRejectedValueOnce(apiError(409, 'PHONE_NUMBER_ALREADY_EXISTS'))
      .mockResolvedValue(makeAuthResponse('CUSTOMER'));
    const { router } = renderApp('/register');

    fireEvent.click(await screen.findByRole('button', { name: 'Google' }));

    expect(await screen.findByText('lan@gmail.com')).toBeInTheDocument();
    expect(screen.getByLabelText('Họ và tên', { selector: '#googleFullName' })).toHaveValue(
      'Tran Thi Lan',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Tạo tài khoản' }));
    expect(await screen.findByText('Vui lòng nhập số điện thoại')).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Số điện thoại', { selector: '#googlePhone' }), {
      target: { value: '0987654321' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Tạo tài khoản' }));
    expect(await screen.findByText('Số điện thoại này đã được sử dụng.')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Tạo tài khoản' }));
    await waitFor(() => expect(router.state.location.pathname).toBe('/'));
    expect(authApi.googleRegister).toHaveBeenLastCalledWith({
      idToken: 'google-id-token',
      fullName: 'Tran Thi Lan',
      phoneNumber: '0987654321',
    });
  });

  it('explains that Google sign-in is for customers only', async () => {
    vi.mocked(authApi.googleLogin).mockRejectedValue(apiError(403, 'GOOGLE_ACCOUNT_NOT_ALLOWED'));
    renderApp('/login');

    fireEvent.click(await screen.findByRole('button', { name: 'Google' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('chỉ dành cho tài khoản khách hàng');
  });
});
