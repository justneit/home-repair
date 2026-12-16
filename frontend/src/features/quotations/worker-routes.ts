export const WORKER_ROUTES = {
  jobs: '/worker/jobs',
  job: (id: number) => `/worker/jobs/${id}`,
  quotations: '/worker/quotations',
  quotation: (id: number) => `/worker/quotations/${id}`,
  bookings: '/worker/bookings',
  booking: (id: number) => `/worker/bookings/${id}`,
};
