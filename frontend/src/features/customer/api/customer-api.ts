import type { PasswordInputValues } from '@/features/auth/schemas/password-change-schema';
import type { AuthUser } from '@/features/auth/types/auth';
import type { AddressInput, ProfileInput } from '@/features/customer/customer-schemas';
import { apiClient } from '@/services/api-client';

export interface LocationOption {
  code: string;
  name: string;
}

export interface Address extends AddressInput {
  id: number;
  provinceName: string;
  wardName: string;
  isDefault: boolean;
}

const base = '/v1/customer';
export const customerPhotoPath = base + '/profile/photo';

export const customerApi = {
  async updateProfile(values: ProfileInput) {
    return (await apiClient.patch<AuthUser>(base + '/profile', values)).data;
  },
  async readPhoto(version: string, signal: AbortSignal) {
    return (
      await apiClient.get<Blob>(customerPhotoPath, {
        params: { v: version },
        responseType: 'blob',
        signal,
      })
    ).data;
  },
  async uploadPhoto(photo: File) {
    const data = new FormData();
    data.append('photo', photo);
    return (
      await apiClient.put<AuthUser>(customerPhotoPath, data, {
        headers: { 'Content-Type': 'multipart/form-data' },
      })
    ).data;
  },
  async removePhoto() {
    return (await apiClient.delete<AuthUser>(customerPhotoPath)).data;
  },
  async listAddresses() {
    return (await apiClient.get<Address[]>(base + '/addresses')).data;
  },
  async saveAddress({ id, values }: { id?: number; values: AddressInput }) {
    const response =
      id === undefined
        ? await apiClient.post<Address>(base + '/addresses', values)
        : await apiClient.put<Address>(base + '/addresses/' + id, values);
    return response.data;
  },
  async deleteAddress(id: number) {
    await apiClient.delete(base + '/addresses/' + id);
  },
  async setDefault(id: number) {
    await apiClient.put(base + '/addresses/' + id + '/default');
  },
  async provinces() {
    return (await apiClient.get<LocationOption[]>(base + '/locations/provinces')).data;
  },
  async wards(province: string) {
    return (
      await apiClient.get<LocationOption[]>(base + '/locations/provinces/' + province + '/wards')
    ).data;
  },
  async streets(province: string, ward: string, signal: AbortSignal) {
    return (
      await apiClient.get<string[]>(
        `${base}/locations/provinces/${province}/wards/${ward}/streets`,
        { signal },
      )
    ).data;
  },
  async changePassword(values: PasswordInputValues) {
    await apiClient.put(base + '/settings/password', values, { withCredentials: true });
  },
};
