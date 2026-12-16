import axios, { AxiosError, type AxiosAdapter, type InternalAxiosRequestConfig } from 'axios';
import { authApi } from '@/features/auth/api/auth-api';
import { installAuthInterceptors } from '@/features/auth/api/auth-interceptors';
import { authStore } from '@/features/auth/session/auth-store';
import { apiError, makeAuthResponse } from '@/test/test-utils';

vi.mock('@/features/auth/api/auth-api', async () =>
  (await import('@/test/mock-auth-api')).mockAuthApiModule(),
);

/** Fake backend: accepts only `Bearer fresh-token`, answers 401 TOKEN_EXPIRED otherwise. */
function respond(config: InternalAxiosRequestConfig) {
  const authorized = config.headers.get('Authorization') === 'Bearer fresh-token';
  const response = {
    data: authorized ? { ok: true } : { status: 401, code: 'TOKEN_EXPIRED' },
    status: authorized ? 200 : 401,
    statusText: '',
    headers: {},
    config,
  };
  if (!authorized) {
    throw new AxiosError('Unauthorized', AxiosError.ERR_BAD_REQUEST, config, null, response);
  }
  return response;
}

describe('auth interceptors', () => {
  const adapter = vi.fn<AxiosAdapter>(async (config) => respond(config));
  const client = axios.create({ adapter });
  let uninstall: () => void;

  beforeEach(() => {
    vi.resetAllMocks();
    adapter.mockImplementation(async (config) => respond(config));
    authStore.reset();
    authStore.setSession(makeAuthResponse('CUSTOMER', 'expired-token'));
    vi.mocked(authApi.refresh).mockImplementation(
      () =>
        new Promise((resolve) =>
          setTimeout(() => resolve(makeAuthResponse('CUSTOMER', 'fresh-token')), 10),
        ),
    );
    uninstall = installAuthInterceptors(client);
  });

  afterEach(() => uninstall());

  it('attaches the in-memory access token', async () => {
    authStore.setSession(makeAuthResponse('CUSTOMER', 'fresh-token'));

    await client.get('/protected');

    expect(adapter.mock.calls[0][0].headers.get('Authorization')).toBe('Bearer fresh-token');
    expect(authApi.refresh).not.toHaveBeenCalled();
  });

  it('refreshes an expired access token and retries the request once', async () => {
    const response = await client.get('/protected');

    expect(response.data).toEqual({ ok: true });
    expect(authApi.refresh).toHaveBeenCalledTimes(1);
    expect(adapter).toHaveBeenCalledTimes(2);
    expect(authStore.getAccessToken()).toBe('fresh-token');
  });

  it('uses a single refresh for concurrent failing requests', async () => {
    const responses = await Promise.all([
      client.get('/a'),
      client.get('/b'),
      client.post('/c', { x: 1 }),
    ]);

    expect(responses.map((response) => response.status)).toEqual([200, 200, 200]);
    expect(authApi.refresh).toHaveBeenCalledTimes(1);
    expect(adapter).toHaveBeenCalledTimes(6);
  });

  it('clears the session and rejects when the refresh fails', async () => {
    vi.mocked(authApi.refresh).mockRejectedValue(apiError(401, 'REFRESH_TOKEN_EXPIRED'));

    await expect(client.get('/protected')).rejects.toMatchObject({ response: { status: 401 } });

    expect(authStore.getState()).toEqual({ status: 'unauthenticated', user: null });
    expect(authStore.getAccessToken()).toBeNull();
  });

  it('does not refresh for requests that opt out (login, register, refresh, logout)', async () => {
    await expect(
      client.post('/v1/auth/login', {}, { skipAuthRefresh: true }),
    ).rejects.toBeInstanceOf(AxiosError);

    expect(authApi.refresh).not.toHaveBeenCalled();
    expect(adapter).toHaveBeenCalledTimes(1);
  });

  it('does not loop when the retried request is still unauthorized', async () => {
    vi.mocked(authApi.refresh).mockResolvedValue(makeAuthResponse('CUSTOMER', 'still-wrong'));

    await expect(client.get('/protected')).rejects.toMatchObject({ response: { status: 401 } });

    expect(authApi.refresh).toHaveBeenCalledTimes(1);
    expect(adapter).toHaveBeenCalledTimes(2);
  });

  it('ignores errors other than 401', async () => {
    adapter.mockImplementation(async (config) => {
      throw new AxiosError('Forbidden', AxiosError.ERR_BAD_REQUEST, config, null, {
        data: { status: 403, code: 'FORBIDDEN' },
        status: 403,
        statusText: '',
        headers: {},
        config,
      });
    });

    await expect(client.get('/admin-only')).rejects.toMatchObject({ response: { status: 403 } });
    expect(authApi.refresh).not.toHaveBeenCalled();
  });
});
