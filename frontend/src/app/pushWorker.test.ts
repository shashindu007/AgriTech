import { beforeEach, describe, expect, it, vi } from 'vitest'
import code from '../../public/push-worker.js?raw'

const SITE = 'https://agritech.test'

type Handler = (event: object) => void

const handlers: Record<string, Handler> = {}
const showNotification = vi.fn()
const openWindow = vi.fn()
let tabs: { url: string; focus: () => void }[]

beforeEach(() => {
  vi.clearAllMocks()
  tabs = []
  const self = {
    addEventListener: (name: string, handler: Handler) => (handlers[name] = handler),
    location: { origin: SITE },
    registration: { showNotification },
    clients: { matchAll: async () => tabs, openWindow },
  }
  new Function('self', code)(self)
})

function push(data: object | null) {
  handlers.push({ data: data && { json: () => data }, waitUntil: () => {} })
}

async function tap(link: string | undefined) {
  let work: Promise<unknown> | undefined
  const close = vi.fn()
  handlers.notificationclick({
    notification: { close, data: { link } },
    waitUntil: (promise: Promise<unknown>) => (work = promise),
  })
  await work
  expect(close).toHaveBeenCalled()
}

describe('the service worker for push messages (ATC-088)', () => {
  it('shows the news, and the same news only once', () => {
    push({ id: 7, title: 'Your offer was accepted', body: 'Test Beans', link: '/market/orders/5' })

    expect(showNotification).toHaveBeenCalledWith(
      'Your offer was accepted',
      expect.objectContaining({
        body: 'Test Beans',
        tag: 'news-7',
        data: { link: '/market/orders/5' },
      }),
    )
  })

  it('shows something for a message without content, as browsers demand', () => {
    push(null)
    expect(showNotification).toHaveBeenCalledWith('AgriTech Connect', expect.anything())
  })

  it('opens the page of the news, or the tab that already shows it', async () => {
    const focus = vi.fn()
    tabs = [{ url: `${SITE}/farms/new`, focus: vi.fn() }]
    await tap('/market/orders/5')
    expect(openWindow).toHaveBeenCalledWith(`${SITE}/market/orders/5`)
    expect(tabs[0].focus).not.toHaveBeenCalled()

    openWindow.mockClear()
    tabs.push({ url: `${SITE}/market/orders/5`, focus })
    await tap('/market/orders/5')
    expect(focus).toHaveBeenCalled()
    expect(openWindow).not.toHaveBeenCalled()
  })

  it('never opens another website', async () => {
    await tap('https://example.com/bad')
    await tap('//example.com/bad')
    await tap('javascript:alert(1)')
    await tap(undefined)
    expect(openWindow.mock.calls.map(([address]) => address)).toEqual([
      SITE,
      SITE,
      SITE,
      `${SITE}/`,
    ])
  })

  it('has no part that could show an old website', () => {
    expect(Object.keys(handlers).sort()).toEqual(['notificationclick', 'push'])
  })
})
