// Settings the website reads at build time (from .env.local or Cloudflare Pages settings).
// Only names starting with VITE_ reach the browser, so never put a secret in one.
interface ImportMetaEnv {
  /** Sentry project address for the website. Empty = Sentry is off (laptops, tests). */
  readonly VITE_SENTRY_DSN?: string
  /** "production" or "preview", so errors from PR previews are kept apart. */
  readonly VITE_SENTRY_ENVIRONMENT?: string
}
