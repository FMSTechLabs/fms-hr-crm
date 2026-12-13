/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** local | preprod | prod */
  readonly VITE_APP_ENV: string
  /** Gateway base URL; empty means same origin (dev server proxy). */
  readonly VITE_API_BASE_URL?: string
  /** Dev server proxy target. */
  readonly VITE_GATEWAY_URL?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
