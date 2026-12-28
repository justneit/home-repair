import type {
  Page,
  RequestListParams,
  ServiceRequestDetail,
  ServiceRequestPayload,
  ServiceRequestSummary,
} from '@/features/service-requests/types';
import { apiClient } from '@/services/api-client';

const BASE = '/v1/customer/service-requests';

export const serviceRequestKeys = {
  all: ['service-requests'] as const,
  list: (params: RequestListParams) => ['service-requests', 'list', params] as const,
  detail: (id: number) => ['service-requests', 'detail', id] as const,
  attachment: (id: number, attachmentId: number) =>
    ['service-requests', 'attachment', id, attachmentId] as const,
};

function formData(data: ServiceRequestPayload, files: File[]) {
  const body = new FormData();
  body.append('data', new Blob([JSON.stringify(data)], { type: 'application/json' }));
  for (const file of files) body.append('attachments', file);
  return body;
}

const multipart = { headers: { 'Content-Type': 'multipart/form-data' } };

export const serviceRequestsApi = {
  async list({ status, q, page, size }: RequestListParams) {
    return (
      await apiClient.get<Page<ServiceRequestSummary>>(BASE, {
        params: { status: status?.length ? status : undefined, q: q || undefined, page, size },
        // Spring binds repeated parameters (status=A&status=B), not axios' default status[]=A.
        paramsSerializer: { indexes: null },
      })
    ).data;
  },
  async get(id: number) {
    return (await apiClient.get<ServiceRequestDetail>(`${BASE}/${id}`)).data;
  },
  async create(data: ServiceRequestPayload, files: File[]) {
    return (await apiClient.post<ServiceRequestDetail>(BASE, formData(data, files), multipart))
      .data;
  },
  async update(id: number, data: ServiceRequestPayload, files: File[]) {
    return (
      await apiClient.put<ServiceRequestDetail>(`${BASE}/${id}`, formData(data, files), multipart)
    ).data;
  },
  async cancel(id: number, reason: string) {
    return (await apiClient.post<ServiceRequestDetail>(`${BASE}/${id}/cancel`, { reason })).data;
  },
  async reopen(id: number, preferredAt?: string) {
    return (await apiClient.post<ServiceRequestDetail>(`${BASE}/${id}/reopen`, { preferredAt }))
      .data;
  },
  async attachment(id: number, attachmentId: number) {
    return (
      await apiClient.get<Blob>(`${BASE}/${id}/attachments/${attachmentId}`, {
        responseType: 'blob',
      })
    ).data;
  },
};
