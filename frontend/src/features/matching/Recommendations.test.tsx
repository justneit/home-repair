import { fireEvent, render, screen } from '@testing-library/react';
import {
  Explanation,
  MatchRating,
  MatchDistance,
  Recommendations,
  type Match,
} from './Recommendations';

import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
const match: Match = {
  profileId: 2,
  name: 'Thợ',
  category: 'Điện',
  quotationId: 1,
  score: 76.36,
  rating: null,
  reviews: 0,
  completed: 0,
  distanceKm: null,
  reasons: ['Đã duyệt chuyên môn Điện và phục vụ khu vực của bạn'],
  factors: { skill: 90, distance: null, reputation: null, availability: 100, experience: 0 },
};
it('explains a new profile without substituting a rating or location', () => {
  render(
    <>
      <MatchRating match={match} />
      <MatchDistance match={match} />
      <Explanation match={match} />
    </>,
  );
  expect(screen.getByText('Phù hợp 76,36/100')).toBeInTheDocument();
  expect(screen.getByText('Chưa có đánh giá')).toBeInTheDocument();
  expect(screen.getByText(/Đã duyệt chuyên môn/)).not.toBeVisible();
  fireEvent.click(screen.getByText('Vì sao?'));
  expect(screen.getByText(/Đã duyệt chuyên môn/)).toBeVisible();
  expect(screen.queryByText(/km/)).not.toBeInTheDocument();
  expect(screen.queryByText('Homivo đề xuất')).not.toBeInTheDocument();
});
it('shows the server recommendation and estimated distance', () => {
  const rated = { ...match, rating: 4.5, reviews: 2, distanceKm: 4 };
  render(
    <>
      <MatchRating match={rated} />
      <MatchDistance match={rated} />
      <Explanation match={rated} recommended />
    </>,
  );
  expect(screen.getByText('Homivo đề xuất')).toBeInTheDocument();
  expect(screen.getByText(/Khoảng 4 km/)).toBeInTheDocument();
  expect(screen.getByText('4,5 / 5 (2 đánh giá)')).toBeInTheDocument();
});

it('only shows additional workers and hides an empty section', () => {
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: Infinity } } });
  client.setQueryData(
    ['matching', 42],
    [match, { ...match, name: 'An', profileId: 3, quotationId: null }],
  );
  const view = (ids: number[]) => (
    <MemoryRouter>
      <QueryClientProvider client={client}>
        <Recommendations id={42} quotedProfiles={ids} />
      </QueryClientProvider>
    </MemoryRouter>
  );
  const { rerender } = render(view([2]));
  expect(screen.getByRole('link', { name: 'An' })).toBeVisible();
  expect(screen.getAllByRole('link')).toHaveLength(1);
  rerender(view([2, 3]));
  expect(screen.queryByRole('heading')).not.toBeInTheDocument();
});
