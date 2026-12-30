// What this browser can do with push messages (ATC-088). It only talks to the browser; the server
// part is in features/notifications/api/push.ts. public/push-worker.js shows the messages.

/** The browser asks for this file again by itself, so it has no hash in its name. */
const WORKER = '/push-worker.js'

export type PushState =
  /** This browser cannot do it */
  | 'unsupported'
  /** An iPhone or iPad can do it only from the home screen */
  | 'needsHomeScreen'
  /** The user said no. Only the user can change that, in the settings of the browser */
  | 'blocked'
  | 'off'
  | 'on'

export type PushDevice = { state: PushState; subscription?: PushSubscription }

function isSupported(): boolean {
  return 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window
}

/** An iPad says that it is a Mac, but no Mac has a touch screen. */
function isApplePhone(): boolean {
  return (
    /iPhone|iPad|iPod/.test(navigator.userAgent) ||
    (/Macintosh/.test(navigator.userAgent) && navigator.maxTouchPoints > 1)
  )
}

function isOnHomeScreen(): boolean {
  return window.matchMedia('(display-mode: standalone)').matches
}

async function findSubscription(): Promise<PushSubscription | null> {
  const registration = await navigator.serviceWorker.getRegistration()
  return (await registration?.pushManager.getSubscription()) ?? null
}

/** As the server writes it: base64 for web addresses, without "=" at the end. */
function toBase64Url(bytes: ArrayBuffer): string {
  return btoa(String.fromCharCode(...new Uint8Array(bytes)))
    .replaceAll('+', '-')
    .replaceAll('/', '_')
    .replaceAll('=', '')
}

/** With another key than the server has now, the push service refuses every message. */
function isMadeFor(subscription: PushSubscription, serverKey: string): boolean {
  const key = subscription.options.applicationServerKey
  return key === null || toBase64Url(key) === serverKey
}

async function subscribe(serverKey: string): Promise<PushSubscription> {
  await navigator.serviceWorker.register(WORKER)
  const registration = await navigator.serviceWorker.ready
  const before = await registration.pushManager.getSubscription()
  if (before && isMadeFor(before, serverKey)) {
    return before
  }
  await before?.unsubscribe()
  return registration.pushManager.subscribe({
    // The browsers demand it: we never do something in the background without telling the user
    userVisibleOnly: true,
    applicationServerKey: serverKey,
  })
}

/** How it is now, without asking the user anything. */
export async function readPush(serverKey: string): Promise<PushDevice> {
  if (!isSupported()) {
    return { state: isApplePhone() && !isOnHomeScreen() ? 'needsHomeScreen' : 'unsupported' }
  }
  if (Notification.permission === 'denied') {
    return { state: 'blocked' }
  }
  const subscription = await findSubscription()
  if (!subscription || Notification.permission !== 'granted') {
    return { state: 'off' }
  }
  return {
    state: 'on',
    subscription: isMadeFor(subscription, serverKey) ? subscription : await subscribe(serverKey),
  }
}

/**
 * Asks the user and switches it on. Call it only after a tap: browsers block a website that asks by
 * itself, and nobody says yes to a question they do not understand.
 */
export async function turnOnPush(serverKey: string): Promise<PushDevice> {
  const answer = await Notification.requestPermission()
  if (answer !== 'granted') {
    return { state: answer === 'denied' ? 'blocked' : 'off' }
  }
  return { state: 'on', subscription: await subscribe(serverKey) }
}

/**
 * Nothing arrives in this browser any more, also when our server cannot be reached.
 * @returns the address the server may forget
 */
export async function turnOffPush(): Promise<string | undefined> {
  const subscription = isSupported() ? await findSubscription() : null
  await subscription?.unsubscribe()
  return subscription?.endpoint
}
