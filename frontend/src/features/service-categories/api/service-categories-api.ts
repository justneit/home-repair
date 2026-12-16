import { apiClient } from '@/services/api-client';
import type {
  ServiceCategory,
  ServiceCategoryPayload,
} from '@/features/service-categories/types/service-category';

const ADMIN_PATH = '/v1/admin/service-categories';

export const serviceCategoryKeys = {
  active: ['service-categories', 'active'] as const,
  admin: ['service-categories', 'admin'] as const,
};

export const serviceCategoriesApi = {
  /** Public: active categories in display order. */
  listActive: () =>
    apiClient.get<ServiceCategory[]>('/v1/service-categories').then((response) => response.data),

  listAll: () => apiClient.get<ServiceCategory[]>(ADMIN_PATH).then((response) => response.data),

  create: (payload: ServiceCategoryPayload) =>
    apiClient.post<ServiceCategory>(ADMIN_PATH, payload).then((response) => response.data),

  update: (id: number, payload: ServiceCategoryPayload) =>
    apiClient
      .put<ServiceCategory>(`${ADMIN_PATH}/${id}`, payload)
      .then((response) => response.data),

  setActive: (id: number, active: boolean) =>
    apiClient
      .post<ServiceCategory>(`${ADMIN_PATH}/${id}/${active ? 'activate' : 'deactivate'}`)
      .then((response) => response.data),
};
