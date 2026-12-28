import type {
  AdjustmentPayload,
  CompletionPayload,
  CustomerBooking,
  ReschedulePayload,
  TerminationType,
  WorkerBooking,
  WorkerBookingListParams,
  WorkerBookingOverview,
  WorkerBookingSummary,
} from '@/features/bookings/types';
import type { Page } from '@/features/service-requests/types';
import { apiClient } from '@/services/api-client';

const CUSTOMER = '/v1/customer';
const WORKER = '/v1/worker/bookings';

export const bookingKeys = {
  all: ['bookings'] as const,
  forRequest: (requestId: number) => ['bookings', 'request', requestId] as const,
  customerPhoto: (id: number, photoId: number) => ['bookings', 'photo', 'c', id, photoId] as const,
  worker: ['bookings', 'worker'] as const,
  workerList: (params: WorkerBookingListParams) => ['bookings', 'worker', 'list', params] as const,
  workerOverview: ['bookings', 'worker', 'overview'] as const,
  workerDetail: (id: number) => ['bookings', 'worker', 'detail', id] as const,
  workerPhoto: (id: number, photoId: number) => ['bookings', 'photo', 'w', id, photoId] as const,
};

async function post<T>(url: string, body?: unknown) {
  return (await apiClient.post<T>(url, body)).data;
}

/** Customer side: the bookings of the customer's own requests. */
export const customerBookingsApi = {
  requestContact: (id: number) =>
    post<CustomerBooking>(`${CUSTOMER}/bookings/${id}/request-contact`),
  async evidence(id: number, adjustmentId: number) {
    return (
      await apiClient.get<Blob>(`${CUSTOMER}/bookings/${id}/adjustments/${adjustmentId}/evidence`, {
        responseType: 'blob',
      })
    ).data;
  },
  async listForRequest(requestId: number) {
    return (
      await apiClient.get<CustomerBooking[]>(`${CUSTOMER}/service-requests/${requestId}/bookings`)
    ).data;
  },
  cancel: (id: number, reason: string) =>
    post<CustomerBooking>(`${CUSTOMER}/bookings/${id}/cancel`, { reason }),
  reportNoShow: (id: number, reason: string) =>
    post<CustomerBooking>(`${CUSTOMER}/bookings/${id}/no-show`, { reason }),
  decline: (id: number, reason: string) =>
    post<CustomerBooking>(`${CUSTOMER}/bookings/${id}/decline`, { reason }),
  approveAdjustment: (id: number, adjustmentId: number) =>
    post<CustomerBooking>(`${CUSTOMER}/bookings/${id}/adjustments/${adjustmentId}/approve`),
  rejectAdjustment: (id: number, adjustmentId: number, note: string | null) =>
    post<CustomerBooking>(`${CUSTOMER}/bookings/${id}/adjustments/${adjustmentId}/reject`, {
      note,
    }),
  proposeReschedule: (id: number, body: ReschedulePayload) =>
    post<CustomerBooking>(`${CUSTOMER}/bookings/${id}/reschedules`, body),
  acceptReschedule: (id: number, rescheduleId: number) =>
    post<CustomerBooking>(`${CUSTOMER}/bookings/${id}/reschedules/${rescheduleId}/accept`),
  rejectReschedule: (id: number, rescheduleId: number, note: string | null) =>
    post<CustomerBooking>(`${CUSTOMER}/bookings/${id}/reschedules/${rescheduleId}/reject`, {
      note,
    }),
  withdrawReschedule: (id: number, rescheduleId: number) =>
    post<CustomerBooking>(`${CUSTOMER}/bookings/${id}/reschedules/${rescheduleId}/withdraw`),
  confirmCompletion: (id: number) =>
    post<CustomerBooking>(`${CUSTOMER}/bookings/${id}/completion/confirm`),
  reportIssue: (id: number, reason: string) =>
    post<CustomerBooking>(`${CUSTOMER}/bookings/${id}/completion/report-issue`, { reason }),
  dispute: (id: number, reason: string) =>
    post<CustomerBooking>(`${CUSTOMER}/bookings/${id}/dispute`, { reason }),
  async photo(id: number, photoId: number) {
    return (
      await apiClient.get<Blob>(`${CUSTOMER}/bookings/${id}/photos/${photoId}`, {
        responseType: 'blob',
      })
    ).data;
  },
};

/** Worker side: the assigned worker's schedule and service execution. */
export const workerBookingsApi = {
  requestContact: (id: number) => post<WorkerBooking>(`${WORKER}/${id}/request-contact`),
  async list({ status, q, ...rest }: WorkerBookingListParams) {
    return (
      await apiClient.get<Page<WorkerBookingSummary>>(WORKER, {
        params: { ...rest, status: status?.length ? status : undefined, q: q || undefined },
        paramsSerializer: { indexes: null },
      })
    ).data;
  },
  async overview() {
    return (await apiClient.get<WorkerBookingOverview>(`${WORKER}/overview`)).data;
  },
  async get(id: number) {
    return (await apiClient.get<WorkerBooking>(`${WORKER}/${id}`)).data;
  },
  depart: (id: number) => post<WorkerBooking>(`${WORKER}/${id}/depart`),
  arrive: (id: number, code?: string) =>
    post<WorkerBooking>(`${WORKER}/${id}/arrive`, code ? { code } : undefined),
  start: (id: number) => post<WorkerBooking>(`${WORKER}/${id}/start`),
  async proposeAdjustment(id: number, { evidence, ...data }: AdjustmentPayload) {
    const url = `${WORKER}/${id}/adjustments`;
    if (!evidence) return post<WorkerBooking>(url, data);
    const body = new FormData();
    body.append('data', new Blob([JSON.stringify(data)], { type: 'application/json' }));
    body.append('evidence', evidence);
    return (
      await apiClient.post<WorkerBooking>(url, body, {
        headers: { 'Content-Type': 'multipart/form-data' },
      })
    ).data;
  },
  withdrawAdjustment: (id: number, adjustmentId: number) =>
    post<WorkerBooking>(`${WORKER}/${id}/adjustments/${adjustmentId}/withdraw`),
  proposeReschedule: (id: number, body: ReschedulePayload) =>
    post<WorkerBooking>(`${WORKER}/${id}/reschedules`, body),
  acceptReschedule: (id: number, rescheduleId: number) =>
    post<WorkerBooking>(`${WORKER}/${id}/reschedules/${rescheduleId}/accept`),
  rejectReschedule: (id: number, rescheduleId: number, note: string | null) =>
    post<WorkerBooking>(`${WORKER}/${id}/reschedules/${rescheduleId}/reject`, { note }),
  withdrawReschedule: (id: number, rescheduleId: number) =>
    post<WorkerBooking>(`${WORKER}/${id}/reschedules/${rescheduleId}/withdraw`),
  async submitCompletion(
    id: number,
    data: CompletionPayload,
    beforePhotos: File[],
    afterPhotos: File[],
  ) {
    const body = new FormData();
    body.append('data', new Blob([JSON.stringify(data)], { type: 'application/json' }));
    for (const file of beforePhotos) body.append('beforePhotos', file);
    for (const file of afterPhotos) body.append('afterPhotos', file);
    return (
      await apiClient.post<WorkerBooking>(`${WORKER}/${id}/completion`, body, {
        headers: { 'Content-Type': 'multipart/form-data' },
      })
    ).data;
  },
  cancel: (id: number, reason: string) => post<WorkerBooking>(`${WORKER}/${id}/cancel`, { reason }),
  reportNoShow: (id: number, reason: string) =>
    post<WorkerBooking>(`${WORKER}/${id}/no-show`, { reason }),
  terminate: (id: number, type: TerminationType, reason: string) =>
    post<WorkerBooking>(`${WORKER}/${id}/terminate`, { type, reason }),
  dispute: (id: number, reason: string) =>
    post<WorkerBooking>(`${WORKER}/${id}/dispute`, { reason }),
  async photo(id: number, photoId: number) {
    return (
      await apiClient.get<Blob>(`${WORKER}/${id}/photos/${photoId}`, { responseType: 'blob' })
    ).data;
  },
};
