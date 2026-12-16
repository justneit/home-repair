import { isAxiosError, type AxiosInstance, type InternalAxiosRequestConfig } from 'axios';
import { authStore } from '@/features/auth/session/auth-store';
import { refreshSession } from '@/features/auth/session/refresh-session';

declare module 'axios' {
  interface AxiosRequestConfig {
    /** Do not try to refresh the session when this request fails with 401. */
    skipAuthRefresh?: boolean;
    /** Set on the single retry after a refresh, to prevent refresh loops. */
    _authRetried?: boolean;
  }
}

/**
 * Attaches the in-memory access token to requests and, on 401, refreshes the session once and
 * retries the request once. Returns a function that removes the interceptors.
 */
export function installAuthInterceptors(client: AxiosInstance): () => void {
  const requestId = client.interceptors.request.use((config) => {
    const token = authStore.getAccessToken();
    if (token) {
      config.headers.set('Authorization', `Bearer ${token}`);
    }
    return config;
  });

  const responseId = client.interceptors.response.use(undefined, async (error: unknown) => {
    const config = isAxiosError(error)
      ? (error.config as InternalAxiosRequestConfig | undefined)
      : undefined;
    if (
      !isAxiosError(error) ||
      error.response?.status !== 401 ||
      !config ||
      config.skipAuthRefresh ||
      config._authRetried
    ) {
      throw error;
    }

    config._authRetried = true;
    try {
      await refreshSession();
    } catch {
      throw error;
    }
    return client(config);
  });

  return () => {
    client.interceptors.request.eject(requestId);
    client.interceptors.response.eject(responseId);
  };
}
