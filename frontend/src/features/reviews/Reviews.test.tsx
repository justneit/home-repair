import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, fireEvent, screen, waitFor } from '@testing-library/react';
import { apiClient } from '@/services/api-client';
import { BookingReview, Reviews } from './Reviews';
import { Rating } from './Reputation';

vi.mock('@/features/auth/hooks/useAuth', () => ({ useAuth: () => ({ user: { role: 'WORKER' } }) }));
vi.mock('@/services/api-client', () => ({ apiClient: { get: vi.fn(), request: vi.fn() } }));
function show(view: React.ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(<QueryClientProvider client={client}>{view}</QueryClientProvider>);
}
beforeEach(() => vi.resetAllMocks());
it('does not preselect any rating and sends only the chosen feedback', async () => {
  vi.mocked(apiClient.get).mockResolvedValue({ data: { eligible: true, review: null } });
  show(<BookingReview booking={23} />);
  const send = await screen.findByRole('button', { name: 'Gửi đánh giá' });
  expect(send).toBeDisabled();
  expect(screen.getByRole('radio', { name: '5 sao' })).not.toBeChecked();
  fireEvent.click(screen.getByRole('radio', { name: '2 sao' }));
  fireEvent.click(screen.getByLabelText('Đúng giờ'));
  fireEvent.click(send);
  await waitFor(() => expect(apiClient.request).toHaveBeenCalledOnce());
  const config = vi.mocked(apiClient.request).mock.calls[0][0];
  expect(config.url).toBe('/v1/customer/bookings/23/review');
  if (!(config.data instanceof FormData)) throw new Error('Expected multipart data');
  const part = config.data.get('draft');
  if (!(part instanceof Blob)) throw new Error('Missing JSON draft');
  const draft = JSON.parse(await part.text());
  expect(draft).toMatchObject({ rating: 2, tags: ['PUNCTUALITY'] });
});
it('shows no score when there are no reviews', () => {
  show(<Rating score={{ average: null, count: 0 }} />);
  expect(screen.getByText('Chưa có đánh giá')).toBeInTheDocument();
  expect(screen.queryByText(/0 \/ 5/)).toBeNull();
});
it('lets a worker respond but never edit a customer rating', async () => {
  vi.mocked(apiClient.get).mockResolvedValue({
    data: {
      items: [
        {
          id: 8,
          revision: 2,
          author: 'K***',
          rating: 3,
          feedback: 'Đến trễ',
          created: '2026-12-10',
          photos: [],
          tags: [],
          history: [],
        },
      ],
      more: false,
    },
  });
  show(<Reviews scope="worker" />);
  fireEvent.click(await screen.findByRole('button', { name: 'Viết phản hồi' }));
  expect(screen.queryByText('Sửa đánh giá')).toBeNull();
  fireEvent.change(screen.getByRole('textbox'), { target: { value: 'Xin lỗi bạn' } });
  fireEvent.click(screen.getByRole('button', { name: 'Đăng phản hồi' }));
  await waitFor(() =>
    expect(apiClient.request).toHaveBeenCalledWith(
      expect.objectContaining({
        method: 'post',
        url: '/v1/worker/reviews/8/response',
        data: { text: 'Xin lỗi bạn', revision: 2 },
      }),
    ),
  );
});
