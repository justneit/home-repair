import type { AuthResponse, AuthUser } from '@/features/auth/types/auth';

export type AuthStatus = 'initializing' | 'authenticated' | 'unauthenticated';

export interface AuthState {
  status: AuthStatus;
  user: AuthUser | null;
  passwordChangedEmail?: string;
}

/**
 * In-memory session. The access token lives only in this module (never in localStorage or
 * sessionStorage); the refresh token is an HttpOnly cookie that JavaScript cannot read.
 */
let state: AuthState = { status: 'initializing', user: null };
let sessionRevision = 0;
let accessToken: string | null = null;
let accessTokenExpiresAt = 0;
const listeners = new Set<() => void>();

function update(next: AuthState) {
  state = next;
  listeners.forEach((listener) => listener());
}

export const authStore = {
  getState: (): AuthState => state,

  subscribe(listener: () => void): () => void {
    listeners.add(listener);
    return () => listeners.delete(listener);
  },

  getSessionRevision: () => sessionRevision,

  getAccessToken: (): string | null => accessToken,

  getAccessTokenExpiresAt: () => accessTokenExpiresAt,

  setSession(response: AuthResponse) {
    sessionRevision++;
    accessToken = response.accessToken;
    accessTokenExpiresAt = Date.now() + response.expiresIn * 1000;
    update({ status: 'authenticated', user: response.user });
  },

  /** Replaces the signed-in user's data (e.g. a new verification status) and keeps the token. */
  updateUser(user: AuthUser) {
    if (state.status === 'authenticated' && state.user?.id === user.id) {
      update({ status: 'authenticated', user });
    }
  },

  clearSession(passwordChangedEmail?: string) {
    sessionRevision++;
    accessToken = null;
    accessTokenExpiresAt = 0;
    update(
      passwordChangedEmail
        ? { status: 'unauthenticated', user: null, passwordChangedEmail }
        : { status: 'unauthenticated', user: null },
    );
  },

  /** Test helper: back to the state before session restoration. */
  reset() {
    sessionRevision++;
    accessToken = null;
    accessTokenExpiresAt = 0;
    update({ status: 'initializing', user: null });
  },
};
