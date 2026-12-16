import type {
  CustomerQuotation,
  JobDetail,
  JobEligibility,
  JobListParams,
  JobSummary,
  Page,
  PricingPolicy,
  QuotationPayload,
  QuotationSort,
  QuotationStatus,
  WorkerQuotationDetail,
  WorkerQuotationSummary,
} from '@/features/quotations/types';
import { apiClient } from '@/services/api-client';

const JOBS = '/v1/worker/jobs';
const QUOTATIONS = '/v1/worker/quotations';
const customerPath = (requestId: number) => `/v1/customer/service-requests/${requestId}/quotations`;

export const quotationKeys = {
  jobs: ['worker-jobs'] as const,
  jobList: (params: JobListParams) => ['worker-jobs', 'list', params] as const,
  job: (id: number) => ['worker-jobs', 'detail', id] as const,
  jobAttachment: (id: number, attachmentId: number) =>
    ['worker-jobs', 'attachment', id, attachmentId] as const,
  eligibility: ['worker-jobs', 'eligibility'] as const,
  mine: ['worker-quotations'] as const,
  mineList: (status: QuotationStatus | undefined, page: number) =>
    ['worker-quotations', 'list', status ?? 'ALL', page] as const,
  mineDetail: (id: number) => ['worker-quotations', 'detail', id] as const,
  pricing: ['worker-quotations', 'pricing'] as const,
  received: (requestId: number) => ['customer-quotations', requestId] as const,
};

export const jobsApi = {
  async eligibility() {
    return (await apiClient.get<JobEligibility>(`${JOBS}/eligibility`)).data;
  },
  async list({ q, ...params }: JobListParams) {
    return (
      await apiClient.get<Page<JobSummary>>(JOBS, { params: { ...params, q: q || undefined } })
    ).data;
  },
  async get(id: number) {
    return (await apiClient.get<JobDetail>(`${JOBS}/${id}`)).data;
  },
  async attachment(id: number, attachmentId: number) {
    return (
      await apiClient.get<Blob>(`${JOBS}/${id}/attachments/${attachmentId}`, {
        responseType: 'blob',
      })
    ).data;
  },
  async submit(requestId: number, payload: QuotationPayload) {
    return (await apiClient.post<WorkerQuotationDetail>(`${JOBS}/${requestId}/quotations`, payload))
      .data;
  },
};

export const workerQuotationsApi = {
  async list(status: QuotationStatus | undefined, page: number, size: number) {
    return (
      await apiClient.get<Page<WorkerQuotationSummary>>(QUOTATIONS, {
        params: { status, page, size },
      })
    ).data;
  },
  async get(id: number) {
    return (await apiClient.get<WorkerQuotationDetail>(`${QUOTATIONS}/${id}`)).data;
  },
  async pricing() {
    return (await apiClient.get<PricingPolicy>(`${QUOTATIONS}/pricing`)).data;
  },
  async update(id: number, payload: QuotationPayload) {
    return (await apiClient.put<WorkerQuotationDetail>(`${QUOTATIONS}/${id}`, payload)).data;
  },
  async withdraw(id: number, reason: string) {
    return (
      await apiClient.post<WorkerQuotationDetail>(`${QUOTATIONS}/${id}/withdraw`, {
        reason: reason || null,
      })
    ).data;
  },
};

export const customerQuotationsApi = {
  async list(requestId: number, sort: QuotationSort) {
    return (await apiClient.get<CustomerQuotation[]>(customerPath(requestId), { params: { sort } }))
      .data;
  },
  async accept(requestId: number, quotationId: number, revision: number) {
    return (
      await apiClient.post<CustomerQuotation>(`${customerPath(requestId)}/${quotationId}/accept`, {
        revision,
      })
    ).data;
  },
  async reject(requestId: number, quotationId: number, revision: number) {
    return (
      await apiClient.post<CustomerQuotation>(`${customerPath(requestId)}/${quotationId}/reject`, {
        revision,
      })
    ).data;
  },
};
