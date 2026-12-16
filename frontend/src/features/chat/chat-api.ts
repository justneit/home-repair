import type { BookingStatus } from '@/features/bookings/types';
import { apiClient } from '@/services/api-client';

export type Conversation = {
  id: number;
  requestId: number;
  quotationId: number;
  bookingId: number | null;
  bookingStatus: BookingStatus | null;
  appointmentDate: string | null;
  appointmentTime: string | null;
  title: string;
  participantName: string;
  state: 'ACTIVE' | 'GRACE' | 'READ_ONLY';
  reason: string | null;
  activityAt: string;
  closesAt: string | null;
  historyUntil: string | null;
  unread: number;
  peerReadId: number;
  serviceDestination: string;
};

export type Message = {
  id: number;
  senderId: number;
  body: string | null;
  image: boolean;
  createdAt: string;
};

export type CursorPage<T> = { items: T[]; next: number | null };
export type History = { conversation: Conversation; messages: CursorPage<Message> };
export type Draft = { clientId: string; body: string; image?: File };

const base = '/v1/chat';
const messages = (id: number) => `${base}/conversations/${id}/messages`;

export const chatApi = {
  retention: () =>
    apiClient
      .get<{ graceSeconds: number; historySeconds: number; purgeSeconds: number }>(
        `${base}/retention`,
      )
      .then(({ data }) => data),
  list: (q: string, after: number) =>
    apiClient
      .get<CursorPage<Conversation>>(`${base}/conversations`, { params: { q, after } })
      .then(({ data }) => data),
  forRequest: (id: number) =>
    apiClient.get<Conversation[]>(`${base}/requests/${id}/conversations`).then(({ data }) => data),
  unread: () => apiClient.get<{ unread: number }>(`${base}/unread`).then(({ data }) => data.unread),
  history: (id: number, before = 0) =>
    apiClient.get<History>(messages(id), { params: { before } }).then(({ data }) => data),
  send: (id: number, quotationId: number, draft: Draft) => {
    const form = new FormData();
    form.append('quotationId', String(quotationId));
    form.append('clientId', draft.clientId);
    form.append('body', draft.body);
    if (draft.image) form.append('image', draft.image);
    return apiClient
      .post<Message>(messages(id), form, { headers: { 'Content-Type': undefined } })
      .then(({ data }) => data);
  },
  read: (id: number, through: number) =>
    apiClient.put(`${base}/conversations/${id}/read`, undefined, { params: { through } }),
  image: (id: number, messageId: number, signal: AbortSignal) =>
    apiClient
      .get<Blob>(`${messages(id)}/${messageId}/image`, { responseType: 'blob', signal })
      .then(({ data }) => data),
};
