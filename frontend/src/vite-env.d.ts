/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_API_BASE: string;
  /** "true" only on the free cloud demo: shows the "Start demo backend" screen. */
  readonly VITE_DEMO_WAKE?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
