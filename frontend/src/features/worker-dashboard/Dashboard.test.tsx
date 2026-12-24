import { fireEvent, screen, waitFor } from '@testing-library/react';
import { authApi } from '@/features/auth/api/auth-api';
import { authStore } from '@/features/auth/session/auth-store';
import { vietnamToday, addDays } from '@/features/bookings/lib/labels';
import { apiClient } from '@/services/api-client';
import { makeAuthResponse, renderApp } from '@/test/test-utils';

vi.mock('@/features/auth/api/auth-api', async () =>
  (await import('@/test/mock-auth-api')).mockAuthApiModule(),
);

describe('Worker overview', () => {
  beforeEach(() => {
    authStore.reset();
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('WORKER'));
  });
  afterEach(() => vi.restoreAllMocks());

  it('shows current month income, appointments and new jobs, then refreshes availability', async () => {
    const today = vietnamToday();
    const month = today.slice(0, 7);
    let available = true;
    const get = vi.spyOn(apiClient, 'get').mockImplementation(async (path) => {
      if (path.endsWith('/eligibility'))
        return {
          data: {
            eligible: available,
            availability: available ? 'AVAILABLE' : 'UNAVAILABLE',
            issues: available ? [] : ['UNAVAILABLE'],
          },
        };
      if (path.endsWith('/earnings'))
        return {
          data: {
            months: [
              { month: addDays(month + '-01', -1).slice(0, 7), net: 1000000 },
              { month, net: 1250000 },
            ],
          },
        };
      if (path.endsWith('/profile'))
        return {
          data: { verificationStatus: 'APPROVED', serviceAreas: [], serviceCategories: [] },
        };
      if (path.endsWith('/reviews'))
        return { data: { summary: { score: { average: 4.5, count: 8 } } } };
      if (path.endsWith('/bookings'))
        return {
          data: {
            totalElements: 4,
            items: [
              { id: 7, status: 'CONFIRMED', title: 'Lắp rèm', appointment: { time: '10:30:00' } },
            ],
          },
        };
      if (path.endsWith('/jobs'))
        return {
          data: { items: [{ id: 9, title: 'Lắp kệ', createdAt: new Date().toISOString() }] },
        };
      if (path.endsWith('/unread')) return { data: { unread: 0 } };
      return { data: { items: [], totalElements: 2, next: null } };
    });
    const put = vi.spyOn(apiClient, 'put').mockImplementation(async () => {
      available = false;
      return { status: 204 };
    });
    renderApp('/worker');
    expect(await screen.findByText('1.250.000 ₫')).toBeInTheDocument();
    expect(screen.getByText('+25% so với cả tháng trước')).toBeInTheDocument();
    expect(await screen.findByText('4,5 / 5')).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: /10:30 Lắp rèm/ })).toHaveAttribute(
      'href',
      '/worker/bookings/7',
    );
    expect(get).toHaveBeenCalledWith(
      '/v1/worker/bookings',
      expect.objectContaining({
        params: expect.objectContaining({ from: today, to: today, scope: 'ALL' }),
      }),
    );
    expect(await screen.findByRole('link', { name: 'Báo giá cho Lắp kệ' })).toHaveAttribute(
      'href',
      '/worker/jobs/9',
    );
    fireEvent.click(screen.getByRole('switch', { name: 'Nhận việc' }));
    await waitFor(() =>
      expect(screen.getByRole('switch')).toHaveAttribute('aria-checked', 'false'),
    );
    expect(put).toHaveBeenCalledWith('/v1/worker/profile/manage/availability', {
      availability: 'UNAVAILABLE',
    });
    expect(screen.queryByText('Lắp kệ')).not.toBeInTheDocument();
  });
});
