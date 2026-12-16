import type { Coordinates } from './location';

const router = import.meta.env.VITE_ROUTER_URL?.trim();
const profile = import.meta.env.VITE_ROUTER_PROFILE || 'driving';
export const routingAvailable = Boolean(router);
export const motorcycleRouting = import.meta.env.VITE_ROUTER_MODE === 'motorcycle';
/** Goong Maptiles key (public, restrict it to your domains in the Goong console). */
export const goongMaptilesKey = import.meta.env.VITE_GOONG_MAPTILES_KEY?.trim() ?? '';
export const goongStyleUrl =
  import.meta.env.VITE_GOONG_STYLE_URL?.trim() ||
  'https://tiles.goong.io/assets/goong_map_web.json';
export const goongAttribution = '<a href="https://goong.io">© Goong</a>';
export const tileUrl =
  import.meta.env.VITE_MAP_TILE_URL || 'https://tile.openstreetmap.org/{z}/{x}/{y}.png';
export const osmAttribution =
  '<a href="https://www.openstreetmap.org/copyright">© OpenStreetMap</a> contributors';
export const tileAttribution = [osmAttribution, import.meta.env.VITE_MAP_TILE_ATTRIBUTION]
  .filter(Boolean)
  .join(' · ');

function providerUrl(base: string, path: string, params: Record<string, string>) {
  const url = new URL(base.replace(/\/+$/u, '') + '/' + path, window.location.origin);
  if (url.protocol !== 'https:' && !(import.meta.env.DEV && url.protocol === 'http:')) {
    throw new Error('Map provider requires HTTPS');
  }
  url.search = new URLSearchParams(params).toString();
  return url;
}

async function providerJson(url: URL, signal: AbortSignal) {
  const response = await fetch(url, {
    signal: AbortSignal.any([signal, AbortSignal.timeout(12_000)]),
    credentials: 'omit',
    cache: 'no-store',
    referrerPolicy: 'no-referrer',
  });
  if (!response.ok) throw new Error('Map provider unavailable');
  return response.json() as Promise<unknown>;
}

export function requestRoute(from: Coordinates, to: Coordinates, signal: AbortSignal) {
  if (!router) throw new Error('Routing unavailable');
  const pair = [from, to]
    .map(({ latitude, longitude }) => `${longitude.toFixed(6)},${latitude.toFixed(6)}`)
    .join(';');
  const url = providerUrl(router, `route/v1/${encodeURIComponent(profile)}/${pair}`, {
    geometries: 'geojson',
    overview: 'full',
    steps: 'true',
    radiuses: '200;200',
    generate_hints: 'false',
  });
  return providerJson(url, signal);
}
