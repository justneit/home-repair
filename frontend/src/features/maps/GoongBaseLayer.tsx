import { useEffect } from 'react';
import { useMap } from 'react-leaflet';
import { goongAttribution, goongMaptilesKey, goongStyleUrl } from './providers';

/** Adds the Goong key to Goong resources (style, sprites, glyphs, tiles) that do not carry one. */
function withKey(url: string) {
  try {
    const parsed = new URL(url);
    if (!/(^|\.)goong\.io$/u.test(parsed.hostname) || parsed.searchParams.has('api_key')) {
      return { url };
    }
    parsed.searchParams.set('api_key', goongMaptilesKey);
    return { url: parsed.toString() };
  } catch {
    return { url };
  }
}

/**
 * Goong vector base map rendered by MapLibre inside the Leaflet map, so pins, the route line and
 * map controls keep working unchanged. Loaded on demand to keep MapLibre out of other screens.
 */
export function GoongBaseLayer({ onError }: { onError: () => void }) {
  const map = useMap();

  useEffect(() => {
    let active = true;
    let remove: (() => void) | undefined;
    Promise.all([
      import('@maplibre/maplibre-gl-leaflet'),
      import('maplibre-gl'),
      import('maplibre-gl/dist/maplibre-gl-worker.mjs?url'),
      import('maplibre-gl/dist/maplibre-gl.css'),
    ]).then(
      ([{ maplibreGL }, { setWorkerUrl }, { default: workerUrl }]) => {
        if (!active) return;
        // MapLibre looks for its worker next to its own module, which neither the Vite dev
        // pre-bundle nor the production build provides. Point it at the file Vite serves/emits.
        setWorkerUrl(workerUrl);
        const layer = maplibreGL({
          style: goongStyleUrl,
          transformRequest: withKey,
          attributionControl: false,
        });
        layer.addTo(map);
        const gl = layer.getMaplibreMap();
        gl.on('error', (event) => {
          // Ignore isolated tile or sprite errors; report a missing style or a rejected key.
          const status = (event.error as { status?: number } | undefined)?.status;
          if (!gl.isStyleLoaded() || status === 401 || status === 403) onError();
        });
        map.attributionControl?.addAttribution(goongAttribution);
        remove = () => {
          map.attributionControl?.removeAttribution(goongAttribution);
          layer.remove();
        };
      },
      () => {
        if (active) onError();
      },
    );
    return () => {
      active = false;
      remove?.();
    };
  }, [map, onError]);

  return null;
}
