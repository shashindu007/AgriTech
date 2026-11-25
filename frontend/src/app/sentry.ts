// Error tracking with Sentry (Work Plan, Sat 24 Oct). Off when VITE_SENTRY_DSN is not set,
// so laptops and tests never send anything. Before an error leaves the browser, phone
// numbers, emails and exact map points are removed (docs/rules/README.md, privacy).
import * as Sentry from '@sentry/react'
import type { Breadcrumb, ErrorEvent } from '@sentry/react'

const EMAIL = /[\w.+-]+@[\w-]+\.[\w.-]+/g
// Sri Lankan phone numbers: +94 or 0, then 9 digits (spaces or dashes allowed)
const PHONE = /(?:\+94|\b0)(?:[\s-]?\d){9}\b/g
// Map points such as 6.927079 (4 or more decimals = an exact location)
const COORDINATE = /-?\d{1,3}\.\d{4,}/g

/** Replaces phone numbers, emails and exact map points in a text. */
export function scrubText(text: string): string {
  return text.replace(EMAIL, '[email]').replace(PHONE, '[phone]').replace(COORDINATE, '[location]')
}

/** Drops the part after "?", because it can hold a phone number or a location. */
export function stripQuery(url: string): string {
  return url.split('?')[0]
}

/** Runs on every error before it is sent: removes the user and personal data. */
export function scrubEvent(event: ErrorEvent): ErrorEvent {
  delete event.user
  if (event.request) {
    if (event.request.url) {
      event.request.url = stripQuery(event.request.url)
    }
    delete event.request.query_string
    delete event.request.cookies
    delete event.request.data
  }
  if (event.message) {
    event.message = scrubText(event.message)
  }
  for (const exception of event.exception?.values ?? []) {
    if (exception.value) {
      exception.value = scrubText(exception.value)
    }
  }
  return event
}

/** Breadcrumbs are the steps before an error (clicks, page changes, requests). Clean them too. */
export function scrubBreadcrumb(breadcrumb: Breadcrumb): Breadcrumb {
  if (breadcrumb.message) {
    breadcrumb.message = scrubText(breadcrumb.message)
  }
  const url = breadcrumb.data?.url
  if (typeof url === 'string') {
    breadcrumb.data = { ...breadcrumb.data, url: stripQuery(url) }
  }
  return breadcrumb
}

/**
 * Starts Sentry once, before React. Does nothing without a DSN.
 * Returns true when Sentry is on.
 */
export function initSentry(): boolean {
  const dsn = import.meta.env.VITE_SENTRY_DSN
  if (!dsn) {
    return false
  }
  Sentry.init({
    dsn,
    environment: import.meta.env.VITE_SENTRY_ENVIRONMENT ?? 'production',
    // Collect no user, cookies, headers, request/response bodies or query strings
    dataCollection: {
      userInfo: false,
      cookies: false,
      httpHeaders: false,
      httpBodies: [],
      urlQueryParams: false,
    },
    beforeSend: scrubEvent,
    beforeBreadcrumb: scrubBreadcrumb,
  })
  return true
}

/**
 * Options for React's createRoot (React 19). With Sentry on, errors that React catches are
 * sent to Sentry too. With Sentry off, React keeps its normal behaviour (errors in the console).
 */
export function reactRootErrorOptions(sentryOn: boolean) {
  if (!sentryOn) {
    return {}
  }
  return {
    onUncaughtError: Sentry.reactErrorHandler(),
    onCaughtError: Sentry.reactErrorHandler(),
    onRecoverableError: Sentry.reactErrorHandler(),
  }
}
