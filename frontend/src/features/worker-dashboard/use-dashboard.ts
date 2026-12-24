import { useQuery } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { bookingKeys, workerBookingsApi } from '@/features/bookings/api/bookings-api';
import { addDays, vietnamToday } from '@/features/bookings/lib/labels';
import type { WorkerBookingListParams } from '@/features/bookings/types';
import { financeKeys, workerFinanceApi } from '@/features/finance/api';
import {
  jobsApi,
  quotationKeys,
  workerQuotationsApi,
} from '@/features/quotations/api/quotations-api';
import type { JobListParams } from '@/features/quotations/types';
import { read, type Page } from '@/features/reviews/api';

const jobsParams: JobListParams = { quoted: 'NOT_QUOTED', sort: 'NEWEST', page: 0, size: 3 };
const reviewsUrl = '/v1/worker/reviews';

export function useDashboard() {
  const [today, setToday] = useState(() => vietnamToday());
  useEffect(() => {
    const timer = window.setInterval(() => setToday(vietnamToday()), 60000);
    return () => window.clearInterval(timer);
  }, []);
  const month = today.slice(0, 7);
  const previous = addDays(month + '-01', -1).slice(0, 7);
  const from = previous + '-01';
  const income = useQuery({
    queryKey: financeKeys.earnings(from, today),
    queryFn: () => workerFinanceApi.earnings(from, today),
    select: ({ months }) => ({
      net: months.find((row) => row.month === month)?.net ?? 0,
      last: months.find((row) => row.month === previous)?.net ?? 0,
    }),
  });
  // Match the appointments counted in the booking overview, ordered by start time.
  const schedule: WorkerBookingListParams = {
    scope: 'ALL',
    status: ['CONFIRMED', 'ON_THE_WAY', 'ARRIVED', 'IN_PROGRESS'],
    from: today,
    to: today,
    page: 0,
    size: 3,
  };
  const bookings = useQuery({
    queryKey: bookingKeys.workerList(schedule),
    queryFn: () => workerBookingsApi.list(schedule),
  });
  const quotes = useQuery({
    queryKey: quotationKeys.mineList('SUBMITTED', 0),
    queryFn: () => workerQuotationsApi.list('SUBMITTED', 0, 10),
  });
  const reviews = useQuery({
    queryKey: ['reviews', reviewsUrl, {}, 0],
    queryFn: () => read<Page>(reviewsUrl, { page: 0 }),
  });
  const eligibility = useQuery({
    queryKey: quotationKeys.eligibility,
    queryFn: jobsApi.eligibility,
  });
  const jobs = useQuery({
    queryKey: quotationKeys.jobList(jobsParams),
    queryFn: () => jobsApi.list(jobsParams),
    enabled: !!eligibility.data?.eligible,
  });
  return { today, income, bookings, quotes, reviews, eligibility, jobs };
}
