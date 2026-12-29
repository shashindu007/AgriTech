import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore } from '../../../stores/session'
import { WeatherPage } from '../pages/WeatherPage'

// Made-up farm and weather
const heavyRain = {
  alertIds: [71],
  forecastDate: '2027-01-01',
  condition: 'HEAVY_RAIN',
  messageEn: 'Risk of heavy rain',
  forecastValue: 62.5,
  districtId: 4,
  place: { kind: 'PLOT', plotId: 7, plotName: 'North' },
  fetchedAt: '2026-12-30T03:30:00Z',
  crops: [{ cropCycleId: 21, crop: { nameEn: 'Test beans' }, plotName: 'North' }],
}

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })
let alerts: unknown[]
let answer: () => Promise<Response>

beforeEach(() => {
  alerts = []
  answer = async () => json(200, alerts)
  vi.stubGlobal('fetch', async (path: string) => {
    if (path === '/api/weather/alerts/dismiss') {
      alerts = []
      return new Response(null, { status: 204 })
    }
    if (path === '/api/weather/alerts') return answer()
    if (path.includes('/districts')) return json(200, [{ id: 4, nameEn: 'Kandy', active: true }])
    if (path === '/api/farms/farms') return json(200, [{ id: 1, name: 'Hill Farm', districtId: 4 }])
    if (path === '/api/farms/plots') return json(200, [{ id: 7, farmId: 1, name: 'North' }])
    if (path.includes('/warnings')) return json(200, [])
    return json(503, { code: 'SERVICE_UNAVAILABLE' })
  })
  useSessionStore.getState().signIn('token', { id: 1, roles: ['FARMER'] } as never)
  // 30 Dec, 10:00 in Sri Lanka. Only Date is faked, so timers still run.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-30T04:30:00Z'))
})

afterEach(() => {
  vi.useRealTimers()
  useSessionStore.getState().clear()
  vi.unstubAllGlobals()
})

function open(alert: string) {
  const router = createMemoryRouter([{ path: '/weather', element: <WeatherPage /> }], {
    initialEntries: [`/weather?plotId=7&alert=${alert}`],
  })
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

const gone = 'This alert is not shown any more'

describe('A weather alert opened from a notification (ATC-038)', () => {
  it('shows the alert without a note, also after the farmer hides it', async () => {
    alerts = [heavyRain]
    open('HEAVY_RAIN:2027-01-01')

    await userEvent.click(await screen.findByRole('button', { name: /^Hide this alert/ }))

    expect(await screen.findByText(/no weather alerts for your crops now/)).toBeInTheDocument()
    expect(screen.queryByText(gone)).not.toBeInTheDocument()
  })

  it('says that the alert is gone, until another place is chosen', async () => {
    // Another day is another alert
    alerts = [{ ...heavyRain, forecastDate: '2026-12-31' }]
    const router = open('HEAVY_RAIN:2027-01-01')

    expect(await screen.findByText(gone)).toBeInTheDocument()
    expect(screen.getByText(/The weather can still change/)).toBeInTheDocument()

    await userEvent.selectOptions(await screen.findByLabelText('Weather for'), 'A district')
    expect(router.state.location.search).toBe('?place=district')
    expect(screen.queryByText(gone)).not.toBeInTheDocument()
  })

  it('says that the day is over', async () => {
    open('HEAVY_RAIN:2026-12-29')

    expect(
      await screen.findByText('This alert was for Tue 29 Dec. That day is over.'),
    ).toBeInTheDocument()
  })

  it('does not say it is gone while the alerts load', async () => {
    answer = () => new Promise(() => {})
    open('HEAVY_RAIN:2027-01-01')

    expect(await screen.findByText('Loading weather alerts…')).toBeInTheDocument()
    expect(screen.queryByText(gone)).not.toBeInTheDocument()
  })

  it('does not say it is gone when the alerts could not be loaded', async () => {
    answer = async () => json(500, { status: 500 })
    open('HEAVY_RAIN:2027-01-01')

    expect(await screen.findByText('Weather alerts could not be loaded')).toBeInTheDocument()
    expect(screen.queryByText(gone)).not.toBeInTheDocument()
  })

  it.each(['', 'nonsense', 'HEAVY_RAIN:tomorrow'])('ignores a broken link (%s)', async (alert) => {
    open(alert)

    await waitFor(() =>
      expect(screen.getByText(/no weather alerts for your crops now/)).toBeInTheDocument(),
    )
    expect(screen.queryByText(gone)).not.toBeInTheDocument()
  })
})
