import type { AuthUser } from '@/features/auth/types/auth';
import { apiClient } from '@/services/api-client';
import type {
  AdminApplicationDetail,
  AdminApplicationSummary,
  AdminSearchParams,
  ApplicationFiles,
  ApplicationPayload,
  PageResponse,
  WorkerProfile,
  WorkerRegistrationPayload,
  WorkerVerificationOverview,
} from '@/features/worker-verification/types/verification';

const ADMIN_PATH = '/v1/admin/worker-verifications';
const WORKER_PATH = '/v1/worker/verification';

/** Lets the browser set the multipart boundary (the client's default is JSON). */
const multipart = { headers: { 'Content-Type': 'multipart/form-data' } } as const;

export interface RegistrationArea {
  provinceCode: string;
  wardCode: string | null;
  name: string;
}

export const verificationKeys = {
  areas: ['worker-verification', 'areas'] as const,
  mine: ['worker-verification', 'mine'] as const,
  profile: ['worker', 'profile'] as const,
  adminList: (params: AdminSearchParams) =>
    ['worker-verification', 'admin', 'list', params] as const,
  adminDetail: (id: number) => ['worker-verification', 'admin', 'detail', id] as const,
  adminAll: ['worker-verification', 'admin'] as const,
  document: (scope: 'mine' | 'admin', id: number) => ['worker-document', scope, id] as const,
};

/** JSON part `data` plus the file parts, as expected by the backend. */
export function buildApplicationFormData(
  data: ApplicationPayload | WorkerRegistrationPayload,
  files: ApplicationFiles,
): FormData {
  const formData = new FormData();
  formData.append('data', new Blob([JSON.stringify(data)], { type: 'application/json' }));
  for (const part of ['profilePhoto', 'idCardFront', 'idCardBack', 'portrait'] as const) {
    const file = files[part];
    if (file) formData.append(part, file);
  }
  for (const certificate of files.certificates ?? []) {
    formData.append('certificates', certificate);
  }
  return formData;
}

export const workerVerificationApi = {
  listAreas: () => apiClient.get<RegistrationArea[]>('/v1/service-areas').then(({ data }) => data),

  /** Public worker registration (account + first application). */
  register: (data: WorkerRegistrationPayload, files: ApplicationFiles) =>
    apiClient
      .post<AuthUser>('/v1/auth/register/worker', buildApplicationFormData(data, files), {
        ...multipart,
        skipAuthRefresh: true,
      })
      .then((response) => response.data),

  getMine: () =>
    apiClient.get<WorkerVerificationOverview>(WORKER_PATH).then((response) => response.data),

  submit: (data: ApplicationPayload, files: ApplicationFiles) =>
    apiClient
      .post<WorkerVerificationOverview>(
        `${WORKER_PATH}/applications`,
        buildApplicationFormData(data, files),
        multipart,
      )
      .then((response) => response.data),

  getMyDocument: (documentId: number) =>
    apiClient
      .get<Blob>(`${WORKER_PATH}/documents/${documentId}`, { responseType: 'blob' })
      .then((response) => response.data),

  getProfile: () =>
    apiClient.get<WorkerProfile>('/v1/worker/profile').then((response) => response.data),

  adminSearch: (params: AdminSearchParams) =>
    apiClient
      .get<PageResponse<AdminApplicationSummary>>(ADMIN_PATH, { params })
      .then((response) => response.data),

  adminDetail: (applicationId: number) =>
    apiClient
      .get<AdminApplicationDetail>(`${ADMIN_PATH}/${applicationId}`)
      .then((response) => response.data),

  approve: (applicationId: number) =>
    apiClient
      .post<AdminApplicationDetail>(`${ADMIN_PATH}/${applicationId}/approve`)
      .then((response) => response.data),

  reject: (applicationId: number, reason: string) =>
    apiClient
      .post<AdminApplicationDetail>(`${ADMIN_PATH}/${applicationId}/reject`, { reason })
      .then((response) => response.data),

  revoke: (applicationId: number, reason: string) =>
    apiClient
      .post<AdminApplicationDetail>(`${ADMIN_PATH}/${applicationId}/revoke`, { reason })
      .then((response) => response.data),

  getAdminDocument: (documentId: number) =>
    apiClient
      .get<Blob>(`${ADMIN_PATH}/documents/${documentId}`, { responseType: 'blob' })
      .then((response) => response.data),
};
