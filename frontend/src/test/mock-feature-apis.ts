import { vi } from 'vitest';

type ApiObject = Record<string, unknown>;

function mockAll<T extends ApiObject>(api: T): T {
  return Object.fromEntries(Object.keys(api).map((key) => [key, vi.fn()])) as T;
}

/**
 * Factory for `vi.mock('@/features/worker-verification/api/worker-verification-api', ...)`.
 * Keeps the real query keys and helpers; every API call becomes a mock.
 */
export async function mockWorkerVerificationApiModule(importOriginal: () => Promise<unknown>) {
  const actual =
    (await importOriginal()) as typeof import('@/features/worker-verification/api/worker-verification-api');
  return { ...actual, workerVerificationApi: mockAll(actual.workerVerificationApi) };
}

/** Factory for `vi.mock('@/features/service-categories/api/service-categories-api', ...)`. */
export async function mockServiceCategoriesApiModule(importOriginal: () => Promise<unknown>) {
  const actual =
    (await importOriginal()) as typeof import('@/features/service-categories/api/service-categories-api');
  return { ...actual, serviceCategoriesApi: mockAll(actual.serviceCategoriesApi) };
}

/** Factory for `vi.mock('@/features/service-requests/api/service-requests-api', ...)`. */
export async function mockServiceRequestsApiModule(importOriginal: () => Promise<unknown>) {
  const actual =
    (await importOriginal()) as typeof import('@/features/service-requests/api/service-requests-api');
  return { ...actual, serviceRequestsApi: mockAll(actual.serviceRequestsApi) };
}

/** Factory for `vi.mock('@/features/quotations/api/quotations-api', ...)`. */
export async function mockQuotationsApiModule(importOriginal: () => Promise<unknown>) {
  const actual =
    (await importOriginal()) as typeof import('@/features/quotations/api/quotations-api');
  return {
    ...actual,
    jobsApi: mockAll(actual.jobsApi),
    workerQuotationsApi: mockAll(actual.workerQuotationsApi),
    customerQuotationsApi: mockAll(actual.customerQuotationsApi),
  };
}

/** Factory for `vi.mock('@/features/bookings/api/bookings-api', ...)`. */
export async function mockBookingsApiModule(importOriginal: () => Promise<unknown>) {
  const actual = (await importOriginal()) as typeof import('@/features/bookings/api/bookings-api');
  return {
    ...actual,
    customerBookingsApi: mockAll(actual.customerBookingsApi),
    workerBookingsApi: mockAll(actual.workerBookingsApi),
  };
}

/** Factory for `vi.mock('@/features/finance/api', ...)`. */
export async function mockFinanceApiModule(importOriginal: () => Promise<unknown>) {
  const actual = (await importOriginal()) as typeof import('@/features/finance/api');
  return {
    ...actual,
    customerPaymentsApi: mockAll(actual.customerPaymentsApi),
    workerFinanceApi: mockAll(actual.workerFinanceApi),
    vnpayApi: mockAll(actual.vnpayApi),
  };
}
