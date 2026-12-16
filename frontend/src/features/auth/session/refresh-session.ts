import { authApi } from '@/features/auth/api/auth-api';
import { authStore } from '@/features/auth/session/auth-store';
import type { AuthResponse } from '@/features/auth/types/auth';

const REFRESH_LOCK = 'home-repair-auth-refresh';

let inFlight: Promise<AuthResponse> | null = null;

/**
 * Exchanges the refresh cookie for a new access token.
 *
 * - Single-flight: concurrent callers in this tab share one request.
 * - Cross-tab: the Web Locks API serializes refreshes between tabs. The refresh token is rotated
 *   on every call, so a tab that waited sends the cookie the previous tab just received instead
 *   of replaying the old one (which the backend would treat as token reuse).
 * - On failure the session is cleared.
 */
export function refreshSession(): Promise<AuthResponse> {
  if (inFlight) return inFlight;
  const revision = authStore.getSessionRevision();
  inFlight = withCrossTabLock(() => authApi.refresh())
    .then((response) => {
      if (authStore.getSessionRevision() !== revision) throw new Error('Session changed');
      authStore.setSession(response);
      return response;
    })
    .catch((error: unknown) => {
      if (authStore.getSessionRevision() === revision) authStore.clearSession();
      throw error;
    })
    .finally(() => {
      inFlight = null;
    });
  return inFlight;
}

function withCrossTabLock<T>(task: () => Promise<T>): Promise<T> {
  if (typeof navigator !== 'undefined' && navigator.locks?.request) {
    return navigator.locks.request(REFRESH_LOCK, task);
  }
  return task();
}
