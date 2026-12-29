// A browser that can show push messages, for tests (ATC-088): jsdom has none of it.
import { vi } from 'vitest'

export const SERVER_KEY = 'BFakeServerKey-_'

export type PushBrowser = ReturnType<typeof stubPushBrowser>

/** 65 real bytes are not needed: only the comparison with the key of the server matters. */
function toBytes(base64Url: string): ArrayBuffer {
  const text = atob(base64Url.replaceAll('-', '+').replaceAll('_', '/'))
  return Uint8Array.from(text, (letter) => letter.charCodeAt(0)).buffer
}

/**
 * @param answer what the user says when the browser asks
 */
export function stubPushBrowser(answer: NotificationPermission = 'granted') {
  const browser = {
    permission: 'default' as NotificationPermission,
    /** The address of the subscription, or null */
    endpoint: null as string | null,
    keyUsed: SERVER_KEY,
    timesAsked: 0,
    subscribeFails: false,
    /** As if it was turned on before the page opened */
    alreadyOn(keyUsed = SERVER_KEY) {
      browser.permission = 'granted'
      browser.endpoint = 'https://push.test/before'
      browser.keyUsed = keyUsed
    },
  }

  const subscription = () =>
    browser.endpoint === null
      ? null
      : {
          endpoint: browser.endpoint,
          options: { applicationServerKey: toBytes(browser.keyUsed) },
          toJSON: () => ({ endpoint: browser.endpoint, keys: { p256dh: 'key', auth: 'secret' } }),
          unsubscribe: async () => {
            browser.endpoint = null
            return true
          },
        }

  const registration = {
    pushManager: {
      getSubscription: async () => subscription(),
      subscribe: async (options: PushSubscriptionOptionsInit) => {
        if (browser.subscribeFails) throw new DOMException('Test problem', 'AbortError')
        browser.keyUsed = String(options.applicationServerKey)
        browser.endpoint = 'https://push.test/new'
        return subscription()
      },
    },
  }

  vi.stubGlobal('PushManager', class {})
  vi.stubGlobal('Notification', {
    get permission() {
      return browser.permission
    },
    requestPermission: async () => {
      browser.timesAsked++
      browser.permission = answer
      return answer
    },
  })
  vi.stubGlobal('navigator', {
    userAgent: 'Test',
    maxTouchPoints: 0,
    onLine: true,
    serviceWorker: {
      register: async () => registration,
      ready: Promise.resolve(registration),
      getRegistration: async () => registration,
    },
  })
  return browser
}
