import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore } from '../../../stores/session'
import { accessibilityProblems } from '../../../test/axe'
import { SERVER_KEY, stubPushBrowser } from '../../../test/pushBrowser'
import { PushDeviceCard } from '../components/PushDeviceCard'

const PATH = '/api/notifications/push-subscriptions'

let requests: { method?: string; body: unknown }[]
let status: number

beforeEach(() => {
  requests = []
  status = 204
  useSessionStore.getState().signIn('token-1', { id: 1, fullName: 'Test Person' })
})

afterEach(() => vi.unstubAllGlobals())

function renderCard() {
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    expect(path).toBe(PATH)
    requests.push({ method: init?.method, body: JSON.parse(String(init?.body)) })
    return new Response(null, { status })
  })
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <PushDeviceCard serverKey={SERVER_KEY} />
    </QueryClientProvider>,
  )
}

const button = (name: string) => screen.findByRole('button', { name })
const TURN_ON = 'Turn on for this device'
const TURN_OFF = 'Turn off for this device'

describe('Push messages on this device (ATC-088)', () => {
  it('asks for permission only after a tap, and turns on and off', async () => {
    const browser = stubPushBrowser()
    renderCard()
    const on = await button(TURN_ON)
    expect(browser.timesAsked).toBe(0)
    expect(await accessibilityProblems()).toEqual([])

    await userEvent.click(on)
    expect(await screen.findByText(/This device now gets messages/)).toBeVisible()
    expect(screen.getByText('On')).toBeVisible()
    expect(requests).toEqual([
      {
        method: 'POST',
        body: { endpoint: 'https://push.test/new', keys: { p256dh: 'key', auth: 'secret' } },
      },
    ])

    await userEvent.click(await button(TURN_OFF))
    expect(await screen.findByText('This device gets no more messages.')).toBeVisible()
    expect(browser.endpoint).toBeNull()
    expect(requests[1]).toEqual({ method: 'DELETE', body: { endpoint: 'https://push.test/new' } })
    expect(await button(TURN_ON)).toBeEnabled()
  })

  it('tells the server again when it was already on', async () => {
    stubPushBrowser().alreadyOn()
    renderCard()

    expect(await button(TURN_OFF)).toBeEnabled()
    expect(requests).toHaveLength(1)
  })

  it('is off all the same when the server cannot be told', async () => {
    const browser = stubPushBrowser()
    browser.alreadyOn()
    status = 500
    renderCard()

    await userEvent.click(await button(TURN_OFF))
    expect(await screen.findByText('This device gets no more messages.')).toBeVisible()
    expect(browser.endpoint).toBeNull()
  })

  it('is not on when the server did not save it', async () => {
    const browser = stubPushBrowser()
    status = 500
    renderCard()

    await userEvent.click(await button(TURN_ON))
    expect(await screen.findByRole('alert')).toHaveTextContent('Messages were not turned on')
    expect(browser.endpoint).toBeNull()

    status = 204
    await userEvent.click(await button(TURN_ON))
    expect(await button(TURN_OFF)).toBeEnabled()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('says so when the browser cannot reach its push service', async () => {
    stubPushBrowser().subscribeFails = true
    renderCard()

    await userEvent.click(await button(TURN_ON))
    expect(await screen.findByRole('alert')).toHaveTextContent('Messages were not turned on')
    expect(requests).toEqual([])
  })

  it('explains what to do after a "no"', async () => {
    stubPushBrowser('denied')
    renderCard()

    await userEvent.click(await button(TURN_ON))
    expect(await screen.findByText(/Your browser blocks messages/)).toBeVisible()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
    expect(await accessibilityProblems()).toEqual([])
  })

  it('offers it again when the user closed the question', async () => {
    stubPushBrowser('default')
    renderCard()

    await userEvent.click(await button(TURN_ON))
    expect(await screen.findByText(/got no answer/)).toBeVisible()
    expect(await button(TURN_ON)).toBeEnabled()
  })

  it.each([
    ['iPhone', /First add AgriTech Connect to your home screen/],
    ['Old browser', /This browser cannot show messages/],
  ])('has no button on: %s', async (userAgent, text) => {
    vi.stubGlobal('navigator', { userAgent, maxTouchPoints: 0 })
    vi.stubGlobal('matchMedia', () => ({ matches: false }))
    renderCard()

    expect(await screen.findByText(text)).toBeVisible()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })
})
