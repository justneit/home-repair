import { apiClient } from '@/services/api-client';
import { coordinates, type Coordinates } from './location';

/** Address lookup through the backend (Goong.io); the provider key never reaches the browser. */
const base = '/v1/customer/geocoding';

export interface PlaceSuggestion {
  id: string;
  title: string;
  subtitle: string | null;
  description: string;
}

export async function geocodingAvailable(signal?: AbortSignal) {
  return (await apiClient.get<{ available: boolean }>(base, { signal })).data.available;
}

/** Suggestions for typed text, without coordinates. Biased towards `near` when given. */
export async function searchPlaces(
  query: string,
  near: Coordinates | null,
  signal: AbortSignal,
): Promise<PlaceSuggestion[]> {
  const params: Record<string, string | number> = { q: query };
  if (near) {
    params.latitude = near.latitude;
    params.longitude = near.longitude;
  }
  return (await apiClient.get<PlaceSuggestion[]>(base + '/search', { params, signal })).data;
}

/** Coordinates of a suggestion chosen by the user. */
export async function placeDetails(id: string, signal: AbortSignal) {
  const { data } = await apiClient.get<{ latitude: number; longitude: number; name: string }>(
    base + '/place',
    { params: { id }, signal },
  );
  const point = coordinates(data.latitude, data.longitude);
  if (!point) throw new Error('Invalid place');
  return { point, name: data.name };
}

export async function lookupPlace(point: Coordinates, signal: AbortSignal) {
  return (
    await apiClient.get<{ name: string }>(base + '/reverse', {
      params: { latitude: point.latitude, longitude: point.longitude },
      signal,
    })
  ).data.name;
}
