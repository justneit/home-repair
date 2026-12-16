/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_API_BASE_URL?: string;
  /** OAuth Web client ID; "Sign in with Google" is hidden when unset. */
  readonly VITE_GOOGLE_CLIENT_ID?: string;
  /** Goong Maptiles key; the base map falls back to VITE_MAP_TILE_URL raster tiles when unset. */
  readonly VITE_GOONG_MAPTILES_KEY?: string;
  readonly VITE_GOONG_STYLE_URL?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
