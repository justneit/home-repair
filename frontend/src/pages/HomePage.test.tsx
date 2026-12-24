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
      'Nhà có vấn đề, Homivo có giải pháp.',
    );
    expect(await header.findByRole('link', { name: 'Đăng nhập' })).toHaveAttribute(
      'href',
      '/login',
    );
    expect(header.getByRole('link', { name: 'Đăng ký' })).toHaveAttribute('href', '/register');
    const actions = ['Đăng ký', 'Đăng nhập', 'Trở thành thợ'];
    expect(
      header
        .getAllByRole('link')
        .slice(-3)
        .map((link) => link.textContent),
    ).toEqual(actions);

    fireEvent.click(header.getByRole('button', { name: 'Mở điều hướng' }));
    const mobile = within(header.getByRole('navigation', { name: 'Điều hướng di động' }));
    expect(
      mobile
        .getAllByRole('link')
        .slice(-3)
        .map((link) => link.textContent),
    ).toEqual(actions);
  });

  it('updates the desktop screenshot when a benefit is selected', async () => {
    renderApp('/');
    const section = within(
      await screen.findByRole('region', { name: 'An tâm sửa nhà cùng Homivo' }),
    );
    expect(section.getByRole('img')).toHaveAttribute('src', '/images/homivo-schedule.webp');
    fireEvent.click(section.getByRole('button', { name: /Tìm đúng thợ/ }));
    expect(section.getByRole('img')).toHaveAttribute('src', '/images/homivo-profile.webp');
    fireEvent.click(section.getByRole('button', { name: /Rõ chi phí/ }));
    expect(section.getByRole('img')).toHaveAttribute('src', '/images/homivo-quote.webp');
    expect(section.getByRole('button', { pressed: true })).toHaveTextContent('Rõ chi phí');
  });

  it('opens the Homivo guide from the header and links to the request form', async () => {
    const { router } = renderApp('/');
    const header = within(screen.getByRole('banner'));
    fireEvent.click(header.getByRole('link', { name: 'Cách hoạt động' }));
    expect(
      await screen.findByRole('heading', {
        level: 1,
        name: 'Gửi yêu cầu. Nhận báo giá. Chọn thợ.',
      }),
    ).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/how-it-works');
    expect(screen.queryByText('Câu hỏi thường gặp')).not.toBeInTheDocument();
    expect(screen.queryByText('Ba bước sửa chữa tại nhà')).not.toBeInTheDocument();
    const main = within(screen.getByRole('main'));
    const guide = within(main.getByRole('list', { name: 'Các bước sửa chữa trên Homivo' }));
    expect(guide.getAllByRole('listitem')).toHaveLength(3);
    const support = within(
      main.getByRole('region', { name: 'An tâm vì đã có chúng tôi đồng hành' }),
    );
    expect(support.getByRole('link', { name: 'Vì sao chọn Homivo?' })).toHaveAttribute(
      'href',
      '/#ve-homivo',
    );
    const reviews = within(main.getByRole('region', { name: 'Điểm số và nhận xét' }));
    expect(reviews.getByRole('link', { name: 'Bắt đầu miễn phí' })).toHaveAttribute(
      'href',
      '/customer/requests/new',
    );
    expect(main.getByRole('link', { name: 'Gửi yêu cầu miễn phí' })).toHaveAttribute(
      'href',
      '/customer/requests/new',
    );
  });

  it('starts a request for the chosen service from the hero form and the category cards', async () => {
    const { router } = renderApp('/');
    expect(screen.getByText('Đang tải danh mục dịch vụ…')).toBeInTheDocument();
    const card = await screen.findByRole('link', { name: /Sửa chữa đường nước/ });
    expect(card).toHaveAttribute('href', '/customer/requests/new?category=1');
    expect(within(card).getByText('Gửi yêu cầu')).toBeInTheDocument();

    const form = within(screen.getByRole('form', { name: 'Gửi yêu cầu sửa chữa' }));
    fireEvent.change(form.getByLabelText('Bạn đang cần sửa chữa gì?'), { target: { value: '1' } });
    fireEvent.click(form.getByRole('button', { name: 'Gửi yêu cầu sửa chữa miễn phí' }));
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Đăng yêu cầu sửa chữa' }),
    ).toBeInTheDocument();
    expect(await screen.findByRole('radio', { name: category.name })).toBeChecked();
    await waitFor(() => expect(router.state.location.search).toBe(''));
  });

  it('lets guests start a request from the final CTA', async () => {
    const { router } = renderApp('/');
    fireEvent.click(screen.getByRole('link', { name: 'Gửi yêu cầu sửa chữa' }));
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
    expect(header.getByRole('link', { name: 'Cách hoạt động' })).toHaveAttribute(
      'href',
      '/how-it-works',
    );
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

  it('links active services to requests without worker discovery', async () => {
    renderApp('/services');
    expect(await screen.findByRole('link', { name: new RegExp(category.name) })).toHaveAttribute(
      'href',
      '/customer/requests/new?category=1',
    );
    expect(screen.getByRole('heading', { name: 'Chi phí và thanh toán' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Khu vực phục vụ' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Thợ đã xác minh' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Tìm thợ' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Gửi yêu cầu' })).toHaveAttribute(
      'href',
      '/customer/requests/new',
    );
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

  it.each(['Trở thành thợ', 'Đăng ký làm thợ'])(
    'opens worker registration from %s',
    async (name) => {
      renderApp('/');
      await within(screen.getByRole('banner')).findByRole('link', { name: 'Đăng nhập' });
      const scope = name === 'Trở thành thợ' ? within(screen.getByRole('banner')) : screen;
      fireEvent.click(scope.getByRole('link', { name }));
      expect(
        await screen.findByRole('heading', { name: 'Bước 1/4: Tài khoản' }),
      ).toBeInTheDocument();
    },
  );

  it('explains the Homier benefits below the registration card', async () => {
    renderApp('/become-worker');
    const section = await screen.findByRole('region', { name: 'Đặc quyền của Homier' });
    expect(within(section).getAllByRole('listitem')).toHaveLength(4);
    expect(within(section).getByRole('heading', { name: 'Homier là ai?' })).toBeInTheDocument();
    expect(
      screen
        .getByRole('heading', { name: 'Bước 1/4: Tài khoản' })
        .compareDocumentPosition(section) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
  });

  it('shows the registration process after the Homier benefits', async () => {
    renderApp('/become-worker');
    const process = await screen.findByRole('region', {
      name: 'Quy trình đăng ký trở thành Homier',
    });
    const benefits = screen.getByRole('region', { name: 'Đặc quyền của Homier' });
    expect(
      benefits.compareDocumentPosition(process) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
    const steps = within(process).getAllByRole('listitem');
    expect(steps).toHaveLength(5);
    expect(steps[0]).toHaveTextContent('Đăng ký tài khoản');
    expect(steps[4]).toHaveTextContent('Sau khi được duyệt');
  });

  it('expands and collapses the Homier FAQ at the end of the page', async () => {
    renderApp('/become-worker');
    const faq = await screen.findByRole('region', { name: 'Câu hỏi thường gặp cho Homier' });
    expect(screen.getByRole('main').lastElementChild).toBe(faq);
    expect(screen.getByRole('main').nextElementSibling).toBe(screen.getByRole('contentinfo'));
    expect(within(faq).getAllByRole('group')).toHaveLength(6);
    const question = within(faq).getByText('Đăng ký làm Homier cần chuẩn bị những gì?');
    const answer = within(faq).getByText(/ảnh hai mặt CCCD/);
    expect(answer).not.toBeVisible();
    fireEvent.click(question);
    expect(answer).toBeVisible();
    fireEvent.click(question);
    expect(answer).not.toBeVisible();
  });

  it('redirects old worker registration links to the dedicated page', async () => {
    const { router } = renderApp('/register?role=worker');
    await screen.findByRole('heading', { level: 1, name: 'Khởi đầu hành trình mới cùng Homivo' });
    expect(
      screen.getByRole('heading', { level: 2, name: 'Đăng ký để trở thành Homier' }),
    ).toBeInTheDocument();
    expect(screen.queryByRole('complementary')).not.toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/become-worker');
    const header = within(screen.getByRole('banner'));
    expect(header.getByRole('link', { name: 'Dịch vụ' })).toHaveAttribute('href', '/services');
    expect(header.getByRole('link', { name: 'Đăng ký' })).toHaveAttribute('href', '/register');
    fireEvent.click(header.getByRole('button', { name: 'Mở điều hướng' }));
    const mobile = within(header.getByRole('navigation', { name: 'Điều hướng di động' }));
    expect(mobile.getByRole('link', { name: 'Cách hoạt động' })).toHaveAttribute(
      'href',
      '/how-it-works',
    );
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
