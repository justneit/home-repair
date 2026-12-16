import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import { AxiosError, AxiosHeaders, type AxiosResponse } from 'axios';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { routes } from '@/app/router';
import { AuthProvider } from '@/features/auth/context/AuthProvider';
import type { AuthResponse, AuthUser, Role } from '@/features/auth/types/auth';

/** Renders the real route tree at `path` with fresh query/router state. */
export function renderApp(path: string) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  const view = render(
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <RouterProvider router={router} />
      </AuthProvider>
    </QueryClientProvider>,
  );
  return { ...view, router, queryClient };
}

export function makeUser(role: Role = 'CUSTOMER', overrides: Partial<AuthUser> = {}): AuthUser {
  return {
    id: 1,
    fullName: 'Nguyen Van A',
    email: 'user@example.com',
    phoneNumber: '0901234567',
    role,
    status: 'ACTIVE',
    ...(role === 'WORKER' ? { workerVerificationStatus: 'APPROVED' as const } : {}),
    ...overrides,
  };
}

export function makeAuthResponse(
  role: Role = 'CUSTOMER',
  accessToken = 'access-token',
  userOverrides: Partial<AuthUser> = {},
): AuthResponse {
  return {
    accessToken,
    tokenType: 'Bearer',
    expiresIn: 900,
    user: makeUser(role, userOverrides),
  };
}

/** An Axios error shaped like a backend ErrorResponse. */
export function apiError(
  status: number,
  code: string,
  fieldErrors?: Record<string, string>,
): AxiosError {
  const config = { headers: new AxiosHeaders() };
  const response = {
    status,
    statusText: '',
    headers: {},
    config,
    data: { status, code, message: code, fieldErrors },
  } as AxiosResponse;
  return new AxiosError(code, AxiosError.ERR_BAD_REQUEST, config, null, response);
}
