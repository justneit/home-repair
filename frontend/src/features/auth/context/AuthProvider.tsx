import { useQueryClient } from '@tanstack/react-query';
import { useCallback, useEffect, useMemo, useSyncExternalStore, type ReactNode } from 'react';
import { authApi } from '@/features/auth/api/auth-api';
import { AuthContext, type AuthContextValue } from '@/features/auth/context/auth-context';
import { authStore } from '@/features/auth/session/auth-store';
import { refreshSession } from '@/features/auth/session/refresh-session';
import type { AuthResponse, LoginPayload } from '@/features/auth/types/auth';

const SYNC_CHANNEL = 'home-repair-auth';
type SyncMessage = 'login' | 'logout';

function openSyncChannel(): BroadcastChannel | null {
  return typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel(SYNC_CHANNEL);
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const { status, user, passwordChangedEmail } = useSyncExternalStore(
    authStore.subscribe,
    authStore.getState,
  );

  // Restore the session from the refresh cookie once on startup.
  useEffect(() => {
    if (authStore.getState().status === 'initializing') {
      refreshSession().catch(() => {
        // No valid session: the store is now 'unauthenticated'.
      });
    }
  }, []);

  // Keep other tabs in sync with login/logout.
  useEffect(() => {
    const channel = openSyncChannel();
    if (!channel) return;
    channel.onmessage = (event: MessageEvent<SyncMessage>) => {
      if (event.data === 'logout' && authStore.getState().status !== 'unauthenticated') {
        authStore.clearSession();
        queryClient.clear();
      } else if (event.data === 'login' && authStore.getState().status !== 'authenticated') {
        refreshSession().catch(() => {});
      }
    };
    return () => channel.close();
  }, [queryClient]);

  const broadcast = useCallback((message: SyncMessage) => {
    const channel = openSyncChannel();
    channel?.postMessage(message);
    channel?.close();
  }, []);

  const startSession = useCallback(
    (response: AuthResponse) => {
      queryClient.clear();
      authStore.setSession(response);
      broadcast('login');
    },
    [queryClient, broadcast],
  );

  const login = useCallback(
    async (payload: LoginPayload) => {
      const response = await authApi.login(payload);
      startSession(response);
      return response.user;
    },
    [startSession],
  );

  const endSession = useCallback(
    (changedEmail?: string) => {
      authStore.clearSession(changedEmail);
      queryClient.clear();
      broadcast('logout');
    },
    [queryClient, broadcast],
  );

  const logout = useCallback(async () => {
    try {
      await authApi.logout();
    } catch {
      // The local session is cleared regardless; the refresh token expires on its own.
    } finally {
      endSession();
    }
  }, [endSession]);

  const value = useMemo<AuthContextValue>(
    () => ({ status, user, passwordChangedEmail, login, startSession, logout, endSession }),
    [status, user, passwordChangedEmail, login, startSession, logout, endSession],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
