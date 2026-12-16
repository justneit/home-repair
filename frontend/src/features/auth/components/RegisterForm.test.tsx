import { fireEvent, screen, within } from '@testing-library/react';
import { authApi } from '@/features/auth/api/auth-api';
import { serviceCategoriesApi } from '@/features/service-categories/api/service-categories-api';
import { authStore } from '@/features/auth/session/auth-store';
import { apiError, makeUser, renderApp } from '@/test/test-utils';

vi.mock('@/features/auth/api/auth-api', async () =>
  (await import('@/test/mock-auth-api')).mockAuthApiModule(),
);
vi.mock('@/features/service-categories/api/service-categories-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockServiceCategoriesApiModule(importOriginal),
);

const SENT = { email: 'worker@example.com', expiresInSeconds: 600, resendAfterSeconds: 60 };

const VALID = {
  'Họ và tên': 'Tran Thi B',
  Email: 'worker@example.com',
  'Số điện thoại': '0912 345 678',
  'Mật khẩu': 'ExamplePassword123',
  'Xác nhận mật khẩu': 'ExamplePassword123',
};

function fill(values: Record<string, string>) {
  for (const [label, value] of Object.entries(values)) {
    fireEvent.change(screen.getByLabelText(label), { target: { value } });
  }
}

function submit() {
  fireEvent.click(screen.getByRole('button', { name: 'Đăng ký' }));
}

describe('RegisterForm', () => {
  beforeEach(async () => {
    vi.resetAllMocks();
    authStore.reset();
    vi.mocked(authApi.refresh).mockRejectedValue(apiError(401, 'REFRESH_TOKEN_INVALID'));
    vi.mocked(serviceCategoriesApi.listActive).mockResolvedValue([]);
    renderApp('/register');
    await screen.findByRole('heading', { name: 'Tạo tài khoản' });
  });

  it('offers only customer and worker account types', () => {
    const group = screen.getByRole('group', { name: 'Bạn là' });
    const radios = within(group).getAllByRole('radio');

    expect(radios.map((radio) => (radio as HTMLInputElement).value)).toEqual([
      'CUSTOMER',
      'WORKER',
    ]);
    expect(within(group).getByText('Tôi cần tìm thợ sửa chữa.')).toBeInTheDocument();
    expect(within(group).getByText('Tôi muốn cung cấp dịch vụ.')).toBeInTheDocument();
    expect(screen.queryByText(/quản trị/i)).not.toBeInTheDocument();
  });

  it('validates all fields including the account type', async () => {
    submit();

    expect(await screen.findByText('Vui lòng chọn loại tài khoản')).toBeInTheDocument();
    expect(screen.getByText('Vui lòng nhập họ và tên')).toBeInTheDocument();
    expect(screen.getByText('Vui lòng nhập email')).toBeInTheDocument();
    expect(screen.getByText('Vui lòng nhập số điện thoại')).toBeInTheDocument();
    expect(screen.getByText('Mật khẩu phải có ít nhất 8 ký tự')).toBeInTheDocument();
    expect(authApi.register).not.toHaveBeenCalled();
  });

  it('rejects invalid phone numbers', async () => {
    fill({ ...VALID, 'Số điện thoại': '0123' });
    submit();

    expect(
      await screen.findByText('Số điện thoại di động Việt Nam không hợp lệ'),
    ).toBeInTheDocument();
  });

  it('requires matching password confirmation', async () => {
    fireEvent.click(screen.getByRole('radio', { name: /Khách hàng/ }));
    fill({ ...VALID, 'Xác nhận mật khẩu': 'DifferentPassword1' });
    submit();

    expect(await screen.findByText('Mật khẩu xác nhận không khớp')).toBeInTheDocument();
    expect(authApi.register).not.toHaveBeenCalled();
  });

  it('verifies the email with a code, then registers the customer', async () => {
    vi.mocked(authApi.sendEmailCode).mockResolvedValue(SENT);
    vi.mocked(authApi.verifyEmailCode)
      .mockRejectedValueOnce(apiError(400, 'VERIFICATION_CODE_INVALID'))
      .mockResolvedValue({ verificationToken: 'token-1', expiresInSeconds: 3600 });
    vi.mocked(authApi.register).mockResolvedValue(
      makeUser('CUSTOMER', { email: 'worker@example.com' }),
    );
    fireEvent.click(screen.getByRole('radio', { name: /Khách hàng/ }));
    fill(VALID);
    submit();

    const code = await screen.findByLabelText('Mã xác thực');
    expect(screen.getByText('worker@example.com')).toBeInTheDocument();
    expect(authApi.sendEmailCode).toHaveBeenCalledWith({
      email: 'worker@example.com',
      phoneNumber: '0912 345 678',
    });
    expect(authApi.register).not.toHaveBeenCalled();
    expect(screen.getByRole('button', { name: /Gửi lại mã \(\d+s\)/ })).toBeDisabled();

    fireEvent.change(code, { target: { value: '12a' } });
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận' }));
    expect(await screen.findByText('Vui lòng nhập đủ 6 chữ số')).toBeInTheDocument();

    fireEvent.change(code, { target: { value: '111111' } });
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận' }));
    expect(await screen.findByText('Mã xác thực không đúng.')).toBeInTheDocument();

    fireEvent.change(code, { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận' }));

    expect(await screen.findByRole('heading', { name: 'Đăng nhập' })).toBeInTheDocument();
    expect(authApi.verifyEmailCode).toHaveBeenLastCalledWith({
      email: 'worker@example.com',
      code: '123456',
    });
    expect(screen.getByRole('status')).toHaveTextContent('Đăng ký thành công');
    expect(screen.getByLabelText('Email')).toHaveValue('worker@example.com');
    expect(authApi.register).toHaveBeenCalledWith({
      fullName: 'Tran Thi B',
      email: 'worker@example.com',
      phoneNumber: '0912 345 678',
      password: 'ExamplePassword123',
      role: 'CUSTOMER',
      emailVerificationToken: 'token-1',
    });
  });

  it('replaces the simple form with the verification wizard for workers', async () => {
    fireEvent.click(screen.getByRole('radio', { name: /Thợ sửa chữa/ }));

    expect(await screen.findByRole('heading', { name: 'Bước 1/4: Tài khoản' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Đăng ký' })).not.toBeInTheDocument();
    expect(authApi.register).not.toHaveBeenCalled();
  });

  it('shows duplicate email errors on the email field before sending a code', async () => {
    vi.mocked(authApi.sendEmailCode).mockRejectedValue(apiError(409, 'EMAIL_ALREADY_EXISTS'));
    fireEvent.click(screen.getByRole('radio', { name: /Khách hàng/ }));
    fill(VALID);
    submit();

    expect(await screen.findByText('Email này đã được sử dụng.')).toBeInTheDocument();
    expect(screen.getByLabelText('Email')).toHaveAttribute('aria-invalid', 'true');
    expect(screen.queryByLabelText('Mã xác thực')).not.toBeInTheDocument();
  });

  it('lets the user go back and change the email', async () => {
    vi.mocked(authApi.sendEmailCode).mockResolvedValue(SENT);
    fireEvent.click(screen.getByRole('radio', { name: /Khách hàng/ }));
    fill(VALID);
    submit();
    await screen.findByLabelText('Mã xác thực');

    fireEvent.click(screen.getByRole('button', { name: 'Đổi email' }));

    expect(await screen.findByLabelText('Email')).toHaveValue('worker@example.com');
  });
});
