import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { authApi } from '@/features/auth/api/auth-api';
import { authStore } from '@/features/auth/session/auth-store';
import { serviceCategoriesApi } from '@/features/service-categories/api/service-categories-api';
import { serviceRequestsApi } from '@/features/service-requests/api/service-requests-api';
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

const category = {
  id: 1,
  name: 'Sửa chữa đường nước',
  description: null,
  active: true,
  displayOrder: 1,
};

describe('HomePage', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    authStore.reset();
    vi.mocked(authApi.refresh).mockRejectedValue(apiError(401, 'UNAUTHORIZED'));
    vi.mocked(serviceCategoriesApi.listActive).mockResolvedValue([category]);
  });

  it('shows the brand, headline and guest links', async () => {
    renderApp('/');
    const header = within(screen.getByRole('banner'));
    expect(header.getByRole('link', { name: 'Homivo' })).toHaveAttribute('href', '/');
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(
      'Việc nhà khó, có Homivo lo.',
    );
    expect(await header.findByRole('link', { name: 'Đăng nhập' })).toHaveAttribute(
      'href',
      '/login',
    );
    expect(header.getByRole('link', { name: 'Đăng ký' })).toHaveAttribute('href', '/register');
  });

  it('starts a request for the chosen service from the hero form and the category cards', async () => {
    const { router } = renderApp('/');
    expect(screen.getByText('Đang tải danh mục dịch vụ…')).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: /Sửa chữa đường nước/ })).toHaveAttribute(
      'href',
      '/customer/requests/new?category=1',
    );

    const form = within(screen.getByRole('form', { name: 'Đăng yêu cầu sửa chữa' }));
    fireEvent.change(form.getByLabelText('Bạn cần sửa gì?'), { target: { value: '1' } });
    fireEvent.click(form.getByRole('button', { name: 'Đăng yêu cầu miễn phí' }));
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Đăng yêu cầu sửa chữa' }),
    ).toBeInTheDocument();
    expect(await screen.findByRole('radio', { name: category.name })).toBeChecked();
    await waitFor(() => expect(router.state.location.search).toBe(''));
  });

  it('lets guests start a request from the final CTA', async () => {
    const { router } = renderApp('/');
    fireEvent.click(screen.getByRole('link', { name: 'Đăng yêu cầu sửa chữa' }));
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Đăng yêu cầu sửa chữa' }),
    ).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/customer/requests/new');
  });

  it('restores customer navigation and shows the account actions with initials', async () => {
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('CUSTOMER'));
    const { router } = renderApp('/');
    const header = within(screen.getByRole('banner'));
    const trigger = await header.findByRole('button', { name: 'Tài khoản của Nguyen Van A' });
    expect(trigger).toHaveTextContent('NA');
    expect(header.queryByRole('link', { name: 'Đăng nhập' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Đăng ký làm thợ' })).not.toBeInTheDocument();
    expect(header.getByRole('link', { name: 'Tin nhắn' })).toHaveAttribute(
      'href',
      '/customer/messages',
    );
    const bell = header.getByRole('button', { name: 'Thông báo' });
    fireEvent.click(bell);
    expect(bell).toHaveAttribute('aria-expanded', 'true');
    expect(header.getByRole('link', { name: 'Xem toàn bộ thông báo' })).toHaveAttribute(
      'href',
      '/customer/notifications',
    );
    fireEvent.click(bell);

    fireEvent.click(trigger);
    expect(trigger).toHaveAttribute('aria-expanded', 'true');
    expect(header.getByRole('link', { name: 'Hồ sơ cá nhân' })).toBeInTheDocument();
    expect(header.getByRole('link', { name: 'Địa chỉ của tôi' })).toBeInTheDocument();
    expect(header.getByRole('link', { name: 'Lịch hẹn' })).toBeInTheDocument();
    expect(header.getByRole('link', { name: 'Cài đặt tài khoản' })).toBeInTheDocument();
    expect(header.getByRole('button', { name: 'Đăng xuất' })).toBeInTheDocument();
    fireEvent.keyDown(trigger, { key: 'Escape' });
    expect(trigger).toHaveAttribute('aria-expanded', 'false');
    expect(trigger).toHaveFocus();

    vi.mocked(serviceRequestsApi.list).mockResolvedValue({
      items: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
    });
    fireEvent.click(header.getAllByRole('link', { name: 'Yêu cầu của tôi' })[0]);
    expect(await screen.findByRole('heading', { name: 'Yêu cầu sửa chữa' })).toBeInTheDocument();
    expect(await screen.findByText('Bạn chưa có yêu cầu nào')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/customer/requests');
  });

  it('displays the supplied avatar and falls back to initials if it fails', async () => {
    vi.mocked(authApi.refresh).mockResolvedValue(
      makeAuthResponse('CUSTOMER', 'token', {
        fullName: 'Đỗ Việt Anh',
        avatarUrl: '/images/avatar-test.png',
      }),
    );
    renderApp('/');
    const trigger = await screen.findByRole('button', { name: 'Tài khoản của Đỗ Việt Anh' });
    const avatar = trigger.querySelector('img');
    expect(avatar).toHaveAttribute('src', '/images/avatar-test.png');
    fireEvent.error(avatar!);
    expect(trigger).toHaveTextContent('ĐA');
  });

  it('links active services to requests and has a coming-soon state for worker discovery', async () => {
    const { router } = renderApp('/services');
    expect(await screen.findByRole('link', { name: new RegExp(category.name) })).toHaveAttribute(
      'href',
      '/customer/requests/new?category=1',
    );
    fireEvent.click(screen.getByRole('link', { name: 'Tìm thợ' }));
    await waitFor(() => expect(router.state.location.pathname).toBe('/workers'));
    expect(screen.getByRole('heading', { name: 'Sắp ra mắt' })).toBeInTheDocument();
  });

  it('allows retrying a failed category request and handles an empty result', async () => {
    vi.mocked(serviceCategoriesApi.listActive)
      .mockRejectedValueOnce(new Error('Unavailable'))
      .mockResolvedValueOnce([]);
    renderApp('/');
    expect(await screen.findByText(/Chưa tải được danh mục dịch vụ/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }));
    expect(await screen.findByText(/Hiện chưa có danh mục dịch vụ/)).toBeInTheDocument();
  });

  it('opens the existing worker registration wizard from the worker CTA', async () => {
    renderApp('/');
    await within(screen.getByRole('banner')).findByRole('link', { name: 'Đăng nhập' });
    fireEvent.click(screen.getByRole('link', { name: 'Đăng ký làm thợ' }));
    expect(await screen.findByRole('radio', { name: /Thợ sửa chữa/ })).toBeChecked();
  });

  it('shows the account link for a restored worker session', async () => {
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('WORKER'));
    renderApp('/');
    const header = within(screen.getByRole('banner'));
    expect(await header.findByRole('link', { name: 'Vào tài khoản' })).toHaveAttribute(
      'href',
      '/worker',
    );
    expect(header.queryByRole('link', { name: 'Đăng nhập' })).toBeNull();
    expect(screen.getByRole('link', { name: 'Hồ sơ xác minh của tôi' })).toHaveAttribute(
      'href',
      '/worker/verification',
    );
  });
});
