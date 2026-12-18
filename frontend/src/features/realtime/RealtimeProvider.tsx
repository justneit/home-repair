import { Client, ReconnectionTimeMode } from '@stomp/stompjs';
import { useQueryClient } from '@tanstack/react-query';
import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { authStore } from '@/features/auth/session/auth-store';
import { refreshSession } from '@/features/auth/session/refresh-session';
import { bookingKeys } from '@/features/bookings/api/bookings-api';
import type { WorkerBooking } from '@/features/bookings/types';
import { apiClient } from '@/services/api-client';

import { RealtimeContext, type SendText } from './realtime-context';

type Pending = { finish: (ok: boolean) => void };

export function RealtimeProvider({ children }: { children: ReactNode }) {
  const userId = useAuth().user?.id;
  const queries = useQueryClient();
  const [connectedUser, setConnectedUser] = useState<number>();

  const connection = useRef<Client>(null);
  const pending = useRef(new Map<string, Pending>());
  const sendText = useCallback<SendText>((command) => {
    const client = connection.current;
    if (!client?.connected) return Promise.resolve(false);
    return new Promise((resolve) => {
      const finish = (ok: boolean) => {
        clearTimeout(timeout);
        pending.current.delete(command.clientId);
        resolve(ok);
      };
      const timeout = setTimeout(() => finish(false), 3500);
      pending.current.set(command.clientId, { finish });
      try {
        client.publish({
          destination: '/app/chat.send',
          headers: { 'content-type': 'application/json' },
          body: JSON.stringify(command),
        });
      } catch {
        finish(false);
      }
    });
  }, []);

  useEffect(() => {
    if (!userId) return;
    let active = true;
    const outgoing = pending.current;
    const failPending = () => outgoing.forEach(({ finish }) => finish(false));
    let reconcileTimer: ReturnType<typeof setTimeout> | undefined;
    let recoveryTimer: ReturnType<typeof setTimeout> | undefined;
    const url = new URL(apiClient.defaults.baseURL ?? '/api', window.location.origin);
    url.protocol = url.protocol === 'https:' ? 'wss:' : 'ws:';
    url.pathname = url.pathname.replace(/\/$/, '') + '/v1/realtime';
    url.search = '';
    url.hash = '';

    const reconcile = (checkBookings = true) => {
      if (checkBookings) {
        void queries.invalidateQueries({
          queryKey: [...bookingKeys.worker, 'detail'],
          predicate: (query) =>
            query.isActive() &&
            (query.state.data as WorkerBooking | undefined)?.status === 'ON_THE_WAY',
        });
      }
      void queries.invalidateQueries({ queryKey: ['chat'] });
      void queries.invalidateQueries({ queryKey: ['notifications'] });
      // Payments, wallets and payouts (resource "finance"); only mounted queries refetch.
      void queries.invalidateQueries({ queryKey: ['finance'] });
    };
    let checkBookings = false;
    const queueReconcile = (resource: string) => {
      checkBookings ||= resource === 'notifications';
      if (!reconcileTimer) {
        reconcileTimer = setTimeout(() => {
          reconcileTimer = undefined;
          if (active) reconcile(checkBookings);
          checkBookings = false;
        }, 100);
      }
    };
    const client = new Client({
      brokerURL: url.toString(),
      reconnectDelay: 1000,
      maxReconnectDelay: 20000,
      reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL,
      connectionTimeout: 8000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      beforeConnect: async () => {
        if (authStore.getAccessToken() && authStore.getAccessTokenExpiresAt() <= Date.now()) {
          await refreshSession().catch(() => undefined);
        }
        client.connectHeaders = { Authorization: `Bearer ${authStore.getAccessToken() ?? ''}` };
      },
      onConnect: () => {
        if (!active) return;
        client.subscribe('/user/queue/changes', (frame) => queueReconcile(frame.body), {
          id: 'changes',
        });
        client.subscribe(
          '/user/queue/chat-acks',
          (frame) => {
            const ack = JSON.parse(frame.body) as { clientId: string; messageId?: number };
            outgoing.get(ack.clientId)?.finish(!!ack.messageId);
          },
          { id: 'chat-acks' },
        );
        client.subscribe(
          '/app/ready',
          () => {
            if (!active) return;
            setConnectedUser(userId);
            reconcile();
          },
          { id: 'ready' },
        );
        reconcile();
        clearTimeout(recoveryTimer);
        recoveryTimer = setTimeout(reconcile, 700);
      },
      onWebSocketClose: () => {
        if (active) {
          setConnectedUser(undefined);
          failPending();
          // The normal API interceptor refreshes an expired JWT through the shared auth flow.
          reconcile();
        }
      },
    });
    const unsubscribe = authStore.subscribe(() => {
      const token = authStore.getAccessToken();
      if (token && client.connected && client.connectHeaders.Authorization !== `Bearer ${token}`) {
        client.forceDisconnect();
      }
    });
    connection.current = client;
    client.activate();
    return () => {
      active = false;
      connection.current = null;
      failPending();
      clearTimeout(reconcileTimer);
      clearTimeout(recoveryTimer);
      unsubscribe();
      void client.deactivate({ force: true });
    };
  }, [queries, userId]);

  return (
    <RealtimeContext.Provider
      value={{ connected: userId !== undefined && userId === connectedUser, sendText }}
    >
      {children}
    </RealtimeContext.Provider>
  );
}
