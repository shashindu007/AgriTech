import * as Sentry from '@sentry/react'
import type { ErrorEvent } from '@sentry/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import {
  initSentry,
  reactRootErrorOptions,
  scrubBreadcrumb,
  scrubEvent,
  scrubText,
  stripQuery,
} from './sentry'

// The real Sentry is never started in tests: init is replaced by an empty function
vi.mock('@sentry/react', () => ({
  init: vi.fn(),
  reactErrorHandler: vi.fn(() => vi.fn()),
}))

afterEach(() => {
  vi.unstubAllEnvs()
  vi.clearAllMocks()
})

describe('scrubText', () => {
  it('removes Sri Lankan phone numbers', () => {
    expect(scrubText('Call 0771234567 now')).toBe('Call [phone] now')
    expect(scrubText('Call +94 77 123 4567')).toBe('Call [phone]')
    expect(scrubText('Call 94771234567')).toBe('Call [phone]')
  })

  it('removes email addresses', () => {
    expect(scrubText('No user farmer.one@example.com')).toBe('No user [email]')
  })

  it('removes exact map points', () => {
    expect(scrubText('Plot at 6.927079, 79.861244')).toBe('Plot at [location], [location]')
  })

  it('keeps normal numbers such as prices and IDs', () => {
    expect(scrubText('Offer 17 for Rs 380.50, 12 kg')).toBe('Offer 17 for Rs 380.50, 12 kg')
  })
})

describe('stripQuery', () => {
  it('drops everything after "?"', () => {
    expect(stripQuery('/api/farms/plots?lat=6.9&phone=0771234567')).toBe('/api/farms/plots')
  })

  it('keeps a URL without "?"', () => {
    expect(stripQuery('/prices')).toBe('/prices')
  })
})

describe('scrubEvent', () => {
  it('removes the user, cookies, headers, body and query string', () => {
    const event = {
      user: { id: '5', email: 'farmer.one@example.com' },
      request: {
        url: 'https://example.test/market?phone=0771234567',
        query_string: 'phone=0771234567',
        cookies: { refresh: 'secret' },
        headers: { Referer: 'https://example.test/profile?phone=0771234567' },
        data: '{"phone":"0771234567"}',
      },
    } as unknown as ErrorEvent

    const clean = scrubEvent(event)

    expect(clean.user).toBeUndefined()
    expect(clean.request).toEqual({ url: 'https://example.test/market' })
  })

  it('cleans the error message and exception text', () => {
    const event = {
      message: 'Failed for 0771234567',
      exception: { values: [{ type: 'Error', value: 'Bad email farmer.one@example.com' }] },
    } as ErrorEvent

    const clean = scrubEvent(event)

    expect(clean.message).toBe('Failed for [phone]')
    expect(clean.exception?.values?.[0].value).toBe('Bad email [email]')
  })
})

describe('scrubBreadcrumb', () => {
  it('cleans the message and the request URL', () => {
    const clean = scrubBreadcrumb({
      category: 'fetch',
      message: 'Saved 6.927079',
      data: { method: 'GET', url: '/api/farms/plots?lat=6.927079' },
    })

    expect(clean.message).toBe('Saved [location]')
    expect(clean.data).toEqual({ method: 'GET', url: '/api/farms/plots' })
  })

  it('drops the raw values of a console.log', () => {
    const clean = scrubBreadcrumb({
      category: 'console',
      level: 'log',
      message: 'Buyer 0771234567',
      data: { arguments: ['Buyer', '0771234567'], logger: 'console' },
    })

    expect(clean.message).toBe('Buyer [phone]')
    expect(clean.data).toEqual({ logger: 'console' })
    expect(JSON.stringify(clean)).not.toContain('0771234567')
  })
})

describe('initSentry', () => {
  it('does not start Sentry without a DSN', () => {
    vi.stubEnv('VITE_SENTRY_DSN', '')

    expect(initSentry()).toBe(false)
    expect(Sentry.init).not.toHaveBeenCalled()
  })

  it('starts Sentry with the privacy settings when a DSN is set', () => {
    vi.stubEnv('VITE_SENTRY_DSN', 'https://key@o1.ingest.de.sentry.io/1')
    vi.stubEnv('VITE_SENTRY_ENVIRONMENT', 'preview')

    expect(initSentry()).toBe(true)
    expect(Sentry.init).toHaveBeenCalledWith(
      expect.objectContaining({
        dsn: 'https://key@o1.ingest.de.sentry.io/1',
        environment: 'preview',
        dataCollection: expect.objectContaining({ userInfo: false, httpBodies: [] }),
        beforeSend: scrubEvent,
      }),
    )
  })
})

describe('instrument', () => {
  it('starts Sentry as soon as it is imported', async () => {
    vi.stubEnv('VITE_SENTRY_DSN', 'https://key@o1.ingest.de.sentry.io/1')
    vi.resetModules()

    const { sentryOn } = await import('./instrument')

    expect(sentryOn).toBe(true)
    expect(Sentry.init).toHaveBeenCalledOnce()
  })
})

describe('reactRootErrorOptions', () => {
  it('leaves React alone when Sentry is off', () => {
    expect(reactRootErrorOptions(false)).toEqual({})
  })

  it('sends React errors to Sentry when Sentry is on', () => {
    const options = reactRootErrorOptions(true)

    expect(Object.keys(options)).toEqual(['onUncaughtError', 'onCaughtError', 'onRecoverableError'])
  })
})
