// Starts Sentry. main.tsx imports this file on its first line. JavaScript runs all imports
// in order before any other code in a file, so Sentry is already running while the rest
// of the app (translations, router, pages) loads, and catches errors there too.
import { initSentry } from './sentry'

/** True when Sentry is on (a DSN is set) */
export const sentryOn = initSentry()
