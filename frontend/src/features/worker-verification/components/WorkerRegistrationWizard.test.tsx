import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { authApi } from '@/features/auth/api/auth-api';
import { authStore } from '@/features/auth/session/auth-store';
import { serviceCategoriesApi } from '@/features/service-categories/api/service-categories-api';
import { workerVerificationApi } from '@/features/worker-verification/api/worker-verification-api';
import { apiError, makeUser, renderApp } from '@/test/test-utils';

vi.mock('@/features/auth/api/auth-api', async () =>
  (await import('@/test/mock-auth-api')).mockAuthApiModule(),
);
vi.mock('@/features/worker-verification/api/worker-verification-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockWorkerVerificationApiModule(importOriginal),
);
vi.mock('@/features/service-categories/api/service-categories-api', async (importOriginal) =>
  (await import('@/test/mock-feature-apis')).mockServiceCategoriesApiModule(importOriginal),
);

const tamKy = 'Phường Tam Kỳ, Thành phố Đà Nẵng';
const image = (name: string) => new File(['synthetic'], name, { type: 'image/png' });

function change(label: string, value: string) {
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
}

function next() {
  fireEvent.click(screen.getByRole('button', { name: /Tiếp tục/ }));
}

async function startWizard() {
  renderApp('/become-worker');
  await screen.findByRole('heading', { name: 'Bước 1/4: Tài khoản' });
}

async function completeStepOne() {
  change('Họ và tên', 'Tran Van Tho');
  change('Email', 'tho@example.com');
  change('Số điện thoại', '0912345678');
  change('Mật khẩu', 'ExamplePassword123');
  change('Xác nhận mật khẩu', 'ExamplePassword123');
  next();
  // The email is verified with a code before step 2.
  fireEvent.change(await screen.findByLabelText('Mã xác thực'), { target: { value: '654321' } });
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận' }));
  await screen.findByRole('heading', { name: 'Bước 2/4: Chuyên môn' });
}

async function completeStepTwo() {
  fireEvent.click(await screen.findByRole('checkbox', { name: /Điện dân dụng/ }));
  change('Số năm kinh nghiệm', '5');
  change('Giới thiệu chuyên môn', 'Tôi có 5 năm kinh nghiệm sửa chữa điện dân dụng.');
  change('Khu vực phục vụ', 'Tam Ky');
  fireEvent.click(await screen.findByRole('option', { name: tamKy }));
  next();
  await screen.findByRole('heading', { name: 'Bước 3/4: Xác minh danh tính' });
}

async function completeStepThree() {
  change('Ngày sinh', '1990-05-20');
  change('Địa chỉ thường trú', '12 Nguyễn Trãi, Quận 1, TP. Hồ Chí Minh');
  for (const label of ['Ảnh đại diện', 'CCCD mặt trước', 'CCCD mặt sau', 'Ảnh chân dung']) {
    fireEvent.change(screen.getByLabelText(label), { target: { files: [image(`${label}.png`)] } });
  }
  next();
  await screen.findByRole('heading', { name: 'Bước 4/4: Xem lại và gửi' });
}

describe('WorkerRegistrationWizard', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    authStore.reset();
    vi.mocked(authApi.refresh).mockRejectedValue(apiError(401, 'REFRESH_TOKEN_INVALID'));
    vi.mocked(authApi.sendEmailCode).mockResolvedValue({
      email: 'tho@example.com',
      expiresInSeconds: 600,
      resendAfterSeconds: 60,
    });
    vi.mocked(authApi.verifyEmailCode).mockResolvedValue({
      verificationToken: 'verified-token',
      expiresInSeconds: 3600,
    });
    vi.mocked(workerVerificationApi.getRequirements).mockResolvedValue({
      facePhotoRequired: false,
    });
    vi.mocked(workerVerificationApi.listAreas).mockResolvedValue([
      { provinceCode: '48', wardCode: null, name: 'Thành phố Đà Nẵng' },
      { provinceCode: '48', wardCode: '20341', name: tamKy },
      { provinceCode: '01', wardCode: null, name: 'Thành phố Hà Nội' },
    ]);
    vi.mocked(serviceCategoriesApi.listActive).mockResolvedValue([
      { id: 1, name: 'Điện dân dụng', description: null, active: true, displayOrder: 10 },
      { id: 3, name: 'Sửa chữa máy lạnh', description: null, active: true, displayOrder: 30 },
    ]);
  });

  it('does not advance while the current step is invalid', async () => {
    await startWizard();
    next();

    expect(await screen.findByText('Vui lòng nhập họ và tên')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Bước 1/4: Tài khoản' })).toBeInTheDocument();

    change('Họ và tên', 'Tran Van Tho');
    change('Email', 'tho@example.com');
    change('Số điện thoại', '0912345678');
    change('Mật khẩu', 'ExamplePassword123');
    change('Xác nhận mật khẩu', 'Different123');
    next();
    expect(await screen.findByText('Mật khẩu xác nhận không khớp')).toBeInTheDocument();
  });

  it('loads categories from the API and validates professional information', async () => {
    await startWizard();
    await completeStepOne();

    expect(await screen.findByRole('checkbox', { name: /Sửa chữa máy lạnh/ })).toBeInTheDocument();
    next();
    expect(
      await screen.findByText('Vui lòng chọn ít nhất một danh mục dịch vụ'),
    ).toBeInTheDocument();
    expect(screen.getByText('Vui lòng thêm ít nhất một khu vực phục vụ')).toBeInTheDocument();
    expect(screen.getByText('Giới thiệu cần ít nhất 30 ký tự')).toBeInTheDocument();
  });

  it('selects wards by keyboard and consolidates them under a whole province', async () => {
    await startWizard();
    await completeStepOne();
    const input = screen.getByRole('combobox', { name: 'Khu vực phục vụ' });
    fireEvent.change(input, { target: { value: 'Tam Kỳ' } });
    await screen.findByRole('option', { name: tamKy });
    fireEvent.keyDown(input, { key: 'ArrowDown' });
    fireEvent.keyDown(input, { key: 'Enter' });
    expect(screen.getByText(tamKy)).toBeInTheDocument();
    fireEvent.change(input, { target: { value: 'da nang' } });
    expect(screen.queryByRole('option', { name: tamKy })).toBeNull();
    fireEvent.click(screen.getByRole('option', { name: 'Thành phố Đà Nẵng' }));
    expect(screen.queryByText(tamKy)).toBeNull();
    fireEvent.change(input, { target: { value: 'ha noi' } });
    fireEvent.click(screen.getByRole('option', { name: 'Thành phố Hà Nội' }));
    const list = within(screen.getByRole('list', { name: 'Khu vực đã thêm' }));
    expect(list.getAllByRole('listitem')).toHaveLength(2);
    fireEvent.click(list.getByRole('button', { name: 'Xóa khu vực Thành phố Hà Nội' }));
    expect(list.getAllByRole('listitem')).toHaveLength(1);
  });

  it('lets the worker retry a failed catalogue request and limits the selection to ten areas', async () => {
    const areas = Array.from({ length: 11 }, (_, index) => ({
      provinceCode: String(index + 10),
      wardCode: null,
      name: `Tỉnh ${index + 10}`,
    }));
    vi.mocked(workerVerificationApi.listAreas)
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValue(areas);
    await startWizard();
    await completeStepOne();
    fireEvent.click(await screen.findByRole('button', { name: 'Thử lại' }));
    const input = screen.getByRole('combobox', { name: 'Khu vực phục vụ' });
    await waitFor(() => expect(input).toBeEnabled());
    for (const area of areas.slice(0, 10)) {
      fireEvent.click(input);
      fireEvent.click(screen.getByRole('option', { name: area.name }));
    }
    expect(input).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: 'Xóa khu vực Tỉnh 10' }));
    expect(input).toBeEnabled();
  });

  it('requires adult age, the identity documents and image files', async () => {
    await startWizard();
    await completeStepOne();
    await completeStepTwo();

    const lastYear = new Date().getFullYear() - 1;
    change('Ngày sinh', `${lastYear}-01-01`);
    fireEvent.change(screen.getByLabelText('CCCD mặt trước'), {
      target: { files: [new File(['%PDF'], 'cccd.pdf', { type: 'application/pdf' })] },
    });
    next();

    expect(await screen.findByText('Bạn phải đủ 18 tuổi trở lên')).toBeInTheDocument();
    expect(screen.getByText('Vui lòng tải lên ảnh đại diện')).toBeInTheDocument();
    expect(screen.getByText('Chỉ nhận ảnh JPG, PNG hoặc WEBP')).toBeInTheDocument();
  });

  it('reviews, requires consent and submits everything in one request', async () => {
    vi.mocked(workerVerificationApi.register).mockResolvedValue(
      makeUser('WORKER', { email: 'tho@example.com', workerVerificationStatus: 'PENDING' }),
    );
    await startWizard();
    await completeStepOne();
    await completeStepTwo();
    await completeStepThree();

    const review = screen.getByRole('heading', { name: 'Bước 4/4: Xem lại và gửi' }).parentElement!
      .parentElement!;
    expect(within(review).getByText('tho@example.com')).toBeInTheDocument();
    expect(within(review).getByText('Điện dân dụng')).toBeInTheDocument();
    expect(within(review).getByText(tamKy)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Gửi hồ sơ đăng ký' }));
    expect(await screen.findByText('Bạn cần đồng ý để tiếp tục')).toBeInTheDocument();
    expect(workerVerificationApi.register).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('checkbox', { name: /Tôi đồng ý/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Gửi hồ sơ đăng ký' }));

    expect(await screen.findByRole('heading', { name: 'Đăng nhập' })).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('đang chờ quản trị viên duyệt');
    expect(workerVerificationApi.register).toHaveBeenCalledTimes(1);
    const [payload, files] = vi.mocked(workerVerificationApi.register).mock.calls[0];
    expect(payload).toEqual({
      fullName: 'Tran Van Tho',
      email: 'tho@example.com',
      phoneNumber: '0912345678',
      password: 'ExamplePassword123',
      serviceCategoryIds: [1],
      yearsOfExperience: 5,
      introduction: 'Tôi có 5 năm kinh nghiệm sửa chữa điện dân dụng.',
      serviceAreas: [tamKy],
      dateOfBirth: '1990-05-20',
      residentialAddress: '12 Nguyễn Trãi, Quận 1, TP. Hồ Chí Minh',
      identityDocumentConsent: true,
      emailVerificationToken: 'verified-token',
    });
    expect(authApi.sendEmailCode).toHaveBeenCalledTimes(1);
    expect(files.profilePhoto?.name).toBe('Ảnh đại diện.png');
    expect(files.idCardFront?.name).toBe('CCCD mặt trước.png');
    expect(files.certificates).toEqual([]);
  });

  it('does not ask for a new code when going back without changing the email', async () => {
    await startWizard();
    await completeStepOne();

    fireEvent.click(screen.getByRole('button', { name: /Quay lại/ }));
    expect(await screen.findByText('Email tho@example.com đã được xác thực.')).toBeInTheDocument();
    next();

    expect(
      await screen.findByRole('heading', { name: 'Bước 2/4: Chuyên môn' }),
    ).toBeInTheDocument();
    expect(authApi.sendEmailCode).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: /Quay lại/ }));
    change('Email', 'khac@example.com');
    next();
    expect(await screen.findByLabelText('Mã xác thực')).toBeInTheDocument();
    expect(authApi.sendEmailCode).toHaveBeenCalledTimes(2);
  });

  it('asks to verify again when the verification expired before submitting', async () => {
    vi.mocked(workerVerificationApi.register).mockRejectedValue(
      apiError(400, 'EMAIL_NOT_VERIFIED', { email: 'not verified' }),
    );
    await startWizard();
    await completeStepOne();
    await completeStepTwo();
    await completeStepThree();
    fireEvent.click(screen.getByRole('checkbox', { name: /Tôi đồng ý/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Gửi hồ sơ đăng ký' }));

    expect(await screen.findByRole('heading', { name: 'Bước 1/4: Tài khoản' })).toBeInTheDocument();
    expect(screen.getByText(/Email chưa được xác thực/)).toBeInTheDocument();
    next();
    expect(await screen.findByLabelText('Mã xác thực')).toBeInTheDocument();
  });

  it('returns to the account step when the email is already registered', async () => {
    vi.mocked(workerVerificationApi.register).mockRejectedValue(
      apiError(409, 'EMAIL_ALREADY_EXISTS', { email: 'taken' }),
    );
    await startWizard();
    await completeStepOne();
    await completeStepTwo();
    await completeStepThree();
    fireEvent.click(screen.getByRole('checkbox', { name: /Tôi đồng ý/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Gửi hồ sơ đăng ký' }));

    expect(await screen.findByRole('heading', { name: 'Bước 1/4: Tài khoản' })).toBeInTheDocument();
    expect(screen.getByText('Email này đã được sử dụng.')).toBeInTheDocument();
    await waitFor(() =>
      expect(screen.getByLabelText('Email')).toHaveAttribute('aria-invalid', 'true'),
    );
  });
});
