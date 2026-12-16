import type { PasswordInputValues } from '@/features/auth/schemas/password-change-schema';
import type { LocationOption } from '@/features/customer/api/customer-api';
import type {
  CategorySummary,
  VerificationStatus,
} from '@/features/worker-verification/types/verification';
import { apiClient } from '@/services/api-client';

export type Availability = 'AVAILABLE' | 'UNAVAILABLE';

export const availabilityLabel: Record<Availability, string> = {
  AVAILABLE: 'Đang nhận việc',
  UNAVAILABLE: 'Tạm ngừng nhận việc',
};

export interface AreaSelection {
  provinceCode: string;
  wardCode: string | null;
}

export interface ServiceArea {
  provinceCode: string | null;
  wardCode: string | null;
  name: string;
}

export interface PortfolioDetails {
  title: string;
  description: string;
}

export interface PortfolioItem extends PortfolioDetails {
  id: number;
}

export interface PrivateWorkerProfile {
  id: number;
  fullName: string;
  email: string;
  phoneNumber: string;
  dateOfBirth: string | null;
  residentialAddress: string | null;
  verificationStatus: VerificationStatus;
  latestApplicationStatus: VerificationStatus | null;
  availability: Availability;
  introduction: string;
  yearsOfExperience: number | null;
  serviceCategories: CategorySummary[];
  serviceAreas: ServiceArea[];
  profilePhotoDocumentId: number | null;
  portfolio: PortfolioItem[];
}

export interface PublicWorkerProfile {
  id: number;
  displayName: string;
  verificationStatus: 'APPROVED';
  availability: Availability;
  hasProfilePhoto: boolean;
  introduction: string;
  yearsOfExperience: number;
  serviceCategories: Pick<CategorySummary, 'id' | 'name'>[];
  serviceAreas: string[];
  portfolio: PortfolioItem[];
}

const privatePath = '/v1/worker/profile/manage';
const publicPath = '/v1/workers';

export const profileKeys = {
  mine: ['worker-profile', 'mine'] as const,
  provinces: ['worker-profile', 'provinces'] as const,
  wards: (province: string) => ['worker-profile', 'wards', province] as const,
  publicAll: ['public-worker-profile'] as const,
  public: (id: string) => ['public-worker-profile', id] as const,
};

export const workerProfileApi = {
  mine: () => apiClient.get<PrivateWorkerProfile>(privatePath).then(({ data }) => data),
  public: (id: string) =>
    apiClient
      .get<PublicWorkerProfile>(`${publicPath}/${id}`, { skipAuthRefresh: true })
      .then(({ data }) => data),
  updateContact: (phoneNumber: string) =>
    apiClient.put(privatePath + '/contact', { phoneNumber }).then(() => undefined),
  updateIntroduction: (introduction: string) =>
    apiClient.put(privatePath + '/introduction', { introduction }).then(() => undefined),
  updateAreas: (areas: AreaSelection[]) =>
    apiClient.put(privatePath + '/service-areas', { areas }).then(() => undefined),
  updateAvailability: (availability: Availability) =>
    apiClient.put(privatePath + '/availability', { availability }).then(() => undefined),
  provinces: () =>
    apiClient.get<LocationOption[]>(privatePath + '/locations/provinces').then(({ data }) => data),
  wards: (province: string) =>
    apiClient
      .get<LocationOption[]>(`${privatePath}/locations/provinces/${province}/wards`)
      .then(({ data }) => data),
  portfolioPhoto: (id: number) =>
    apiClient
      .get<Blob>(`${privatePath}/portfolio/${id}/photo`, { responseType: 'blob' })
      .then(({ data }) => data),
  publicPhoto: (id: string, itemId?: number) =>
    apiClient
      .get<Blob>(`${publicPath}/${id}${itemId === undefined ? '' : `/portfolio/${itemId}`}/photo`, {
        responseType: 'blob',
        skipAuthRefresh: true,
      })
      .then(({ data }) => data),
  addPortfolio: ({ photo, ...details }: PortfolioDetails & { photo: File }) => {
    const form = new FormData();
    form.append('data', new Blob([JSON.stringify(details)], { type: 'application/json' }));
    form.append('photo', photo);
    return apiClient.post<PortfolioItem>(privatePath + '/portfolio', form, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
  },
  updatePortfolio: ({ id, ...details }: PortfolioItem) =>
    apiClient.put<PortfolioItem>(`${privatePath}/portfolio/${id}`, details),
  deletePortfolio: (id: number) => apiClient.delete(`${privatePath}/portfolio/${id}`),
  changePassword: (values: PasswordInputValues) => apiClient.put(privatePath + '/password', values),
};
