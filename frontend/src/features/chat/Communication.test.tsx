import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { authApi } from '@/features/auth/api/auth-api';
import { authStore } from '@/features/auth/session/auth-store';
import { apiClient } from '@/services/api-client';
import { makeAuthResponse, renderApp } from '@/test/test-utils';
import type { Conversation } from './chat-api';

vi.mock('@/features/auth/api/auth-api', async () =>
  (await import('@/test/mock-auth-api')).mockAuthApiModule(),
);

describe('Tin nhắn và thông báo', () => {
  beforeEach(() => {
    authStore.reset();
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse());
  });
  afterEach(() => vi.restoreAllMocks());

  it('shows retained history and removes the composer after quotation withdrawal', async () => {
    const conversation: Conversation = {
      id: 7,
      requestId: 42,
      quotationId: 5,
      bookingId: null,
      bookingStatus: null,
      appointmentDate: null,
      appointmentTime: null,
      title: 'Sửa vòi nước',
      participantName: 'Thợ Nguyễn',
      state: 'READ_ONLY',
      reason: 'WITHDRAWN',
      activityAt: new Date().toISOString(),
      closesAt: new Date().toISOString(),
      historyUntil: new Date(Date.now() + 1000 * 60 * 60).toISOString(),
      unread: 1,
      peerReadId: 0,
      serviceDestination: '/customer/requests/42',
    };
    vi.spyOn(apiClient, 'get').mockImplementation(async (path) => ({
      data: path.endsWith('/unread')
        ? { unread: 1 }
        : path.endsWith('/messages')
          ? {
              conversation,
              messages: {
                items: [
                  {
                    id: 15,
                    senderId: 2,
                    body: 'Tôi sẽ kiểm tra vòi nước.',
                    image: false,
                    createdAt: conversation.closesAt,
                  },
                ],
                next: null,
              },
            }
          : { items: [conversation], next: null },
    }));
    const put = vi.spyOn(apiClient, 'put').mockResolvedValue({ status: 204 });
    renderApp('/customer/messages?conversation=7');

    expect(await screen.findByText('Cuộc trò chuyện chỉ có thể xem')).toBeInTheDocument();
    expect(
      screen.queryByRole('navigation', { name: 'Điều hướng tài khoản' }),
    ).not.toBeInTheDocument();
    expect(screen.getByText('Thợ đã rút báo giá.')).toBeInTheDocument();
    expect(screen.getByText('Tôi sẽ kiểm tra vòi nước.')).toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: 'Nội dung tin nhắn' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Xem chi tiết dịch vụ' })).toHaveAttribute(
      'href',
      '/customer/requests/42',
    );
    await waitFor(() =>
      expect(put).toHaveBeenCalledWith('/v1/chat/conversations/7/read', undefined, {
        params: { through: 15 },
      }),
    );
  });

  it('opens the notification bell and marks a notification as read', async () => {
    let read = false;
    vi.spyOn(apiClient, 'get').mockImplementation(async (path) => ({
      data: path.endsWith('/unread')
        ? { unread: path.includes('notifications') && !read ? 1 : 0 }
        : {
            items: [
              {
                id: 8,
                title: 'Có báo giá mới',
                destination: '/customer/requests/42',
                createdAt: new Date().toISOString(),
                readAt: read ? new Date().toISOString() : null,
              },
            ],
            next: null,
          },
    }));
    const put = vi.spyOn(apiClient, 'put').mockImplementation(async () => {
      read = true;
      return { status: 204 };
    });
    renderApp('/customer/settings');
    fireEvent.click(await screen.findByRole('button', { name: 'Thông báo, 1 chưa đọc' }));
    const menu = within(await screen.findByRole('region', { name: 'Thông báo gần đây' }));
    expect(await menu.findByText('Có báo giá mới')).toBeInTheDocument();
    fireEvent.click(menu.getByRole('button', { name: 'Đánh dấu đã đọc' }));
    await waitFor(() => expect(put).toHaveBeenCalledWith('/v1/notifications/8/read'));
    await waitFor(() =>
      expect(menu.queryByRole('button', { name: 'Đánh dấu đã đọc' })).not.toBeInTheDocument(),
    );
    fireEvent.click(menu.getByRole('link', { name: 'Xem toàn bộ thông báo' }));
    expect(await screen.findByRole('group', { name: 'Lọc thông báo' })).toBeInTheDocument();
    expect(await screen.findByText('Có báo giá mới')).toBeInTheDocument();
    expect(
      screen.queryByRole('navigation', { name: 'Điều hướng tài khoản' }),
    ).not.toBeInTheDocument();
  });
});
