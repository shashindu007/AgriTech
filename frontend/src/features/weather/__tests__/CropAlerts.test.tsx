import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import type { WeatherAlert } from '../api/alertQueries'
import { CropAlerts } from '../components/CropAlerts'

// Made-up weather, crops and plots
const heavyRain = {
  alertIds: [71, 72],
  forecastDate: '2026-12-25',
  condition: 'HEAVY_RAIN',
  messageEn: 'Risk of heavy rain',
  messageSi: 'තද වැසි අවදානමක්',
  messageTa: null,
  forecastValue: 62.5,
  districtId: 4,
  place: { kind: 'DISTRICT_TOWN', plotId: 7, plotName: 'North' },
  source: 'OPEN_METEO',
  fetchedAt: '2026-12-23T03:30:00Z',
  crops: [
    { cropCycleId: 21, crop: { nameEn: 'Test beans', nameSi: 'පරීක්ෂණ බෝංචි' }, plotName: 'North' },
    { cropCycleId: 22, crop: { nameEn: 'Test carrot', nameSi: 'පරීක්ෂණ කැරට්' }, plotName: 'South' },
  ],
} as unknown as WeatherAlert

let alerts: WeatherAlert[]
/** Answers the alert list with this status instead */
let listStatus: number | undefined
let offline: boolean
let dismissStatus: number
let dismissed: unknown[]

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status })
}

beforeEach(() => {
  alerts = [heavyRain]
  listStatus = undefined
  offline = false
  dismissStatus = 204
  dismissed = []
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    if (path.includes('/districts')) {
      return json(200, [{ id: 4, nameEn: 'Kandy', nameSi: 'මහනුවර', active: true }])
    }
    if (offline) throw new TypeError('Failed to fetch')
    if (path === '/api/weather/alerts/dismiss') {
      dismissed.push(JSON.parse(String(init?.body)))
      if (dismissStatus !== 204) return json(dismissStatus, { status: dismissStatus })
      alerts = []
      return new Response(null, { status: 204 })
    }
    return listStatus ? json(listStatus, { status: listStatus }) : json(200, alerts)
  })
  // 23 Dec, 10:00 in Sri Lanka. Only Date is faked, so timers still run.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-23T04:30:00Z'))
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
  usePreferencesStore.setState({ language: 'en' })
})

function renderAlerts() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <CropAlerts />
      </MemoryRouter>
    </QueryClientProvider>,
  )
  return client
}

const hideButton = () => screen.findByRole('button', { name: /^Hide this alert/ })

describe('Weather alerts for my crops', () => {
  it('shows the risk with its day, value, crops, place, source and update time', async () => {
    renderAlerts()

    expect(await screen.findByText('Risk of heavy rain: Fri 25 Dec')).toBeInTheDocument()
    expect(screen.getByText('Forecast rain in the day: 62.5 mm')).toBeInTheDocument()
    expect(screen.getByText('Test beans (North)')).toBeInTheDocument()
    expect(screen.getByText('Test carrot (South)')).toBeInTheDocument()
    expect(await screen.findByText(/forecast for Kandy town/)).toHaveTextContent(
      'Forecasts can change. This is a possible risk, not an official warning.',
    )
    expect(screen.getByRole('link', { name: /Open-Meteo/ })).toBeInTheDocument()
    expect(screen.getByText('Wed 23 Dec, 9:00 am')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'See the forecast' })).toHaveAttribute(
      'href',
      '/weather?plotId=7',
    )
    expect(screen.getByRole('link', { name: 'Open farming guidance' })).toHaveAttribute(
      'href',
      '/guidance',
    )
  })

  it('names the plot when the forecast is for its own place (ATC-031)', async () => {
    alerts = [{ ...heavyRain, place: { kind: 'PLOT', plotId: 7, plotName: 'North' } }]
    renderAlerts()

    expect(await screen.findByText(/forecast for the area of North/)).toBeInTheDocument()
    expect(screen.queryByText(/Kandy town/)).not.toBeInTheDocument()
  })

  it('says when the risk is today', async () => {
    alerts = [{ ...heavyRain, forecastDate: '2026-12-23' }]
    renderAlerts()

    expect(await screen.findByText('Risk of heavy rain: today, Wed 23 Dec')).toBeInTheDocument()
  })

  it('shows the risk and the crops in Sinhala', async () => {
    usePreferencesStore.setState({ language: 'si' })
    renderAlerts()

    expect(await screen.findByText('තද වැසි අවදානමක්: Fri 25 Dec')).toBeInTheDocument()
    expect(screen.getByText('පරීක්ෂණ බෝංචි (North)')).toBeInTheDocument()
  })

  it('does not call the weather safe when there is no alert', async () => {
    alerts = []
    renderAlerts()

    expect(await screen.findByText(/no weather alerts for your crops now/)).toHaveTextContent(
      'The weather can still change',
    )
    expect(document.body).not.toHaveTextContent(/\bsafe\b/i)
  })

  it('says that loading failed, and never "no alerts"', async () => {
    listStatus = 500
    renderAlerts()

    expect(await screen.findByRole('alert')).toHaveTextContent('Weather alerts could not be loaded')
    expect(screen.queryByText(/no weather alerts/)).not.toBeInTheDocument()

    listStatus = undefined
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('Risk of heavy rain: Fri 25 Dec')).toBeInTheDocument()
  })

  it('says so without internet instead of loading for ever', async () => {
    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false)
    offline = true
    renderAlerts()

    expect(await screen.findByRole('alert')).toHaveTextContent('could not be loaded')
    expect(screen.queryByText('Loading weather alerts…')).not.toBeInTheDocument()
  })

  it('keeps the alerts and says they may be old when a reload fails', async () => {
    const client = renderAlerts()
    await hideButton()

    listStatus = 500
    await act(() => client.refetchQueries({ queryKey: ['weather', 'alerts'] }))

    expect(await screen.findByRole('alert')).toHaveTextContent('may be old')
    expect(screen.getByText('Risk of heavy rain: Fri 25 Dec')).toBeInTheDocument()
  })

  it.each([401, 403])('shows nothing to someone who is not a farmer (%i)', async (status) => {
    listStatus = status
    renderAlerts()

    await waitFor(() => expect(screen.queryByRole('heading')).not.toBeInTheDocument())
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('hides all alerts of a card and moves the focus to the heading', async () => {
    renderAlerts()
    await userEvent.click(await hideButton())

    expect(await screen.findByText(/no weather alerts for your crops now/)).toBeInTheDocument()
    expect(dismissed).toEqual([{ alertIds: [71, 72] }])
    expect(screen.getByRole('heading', { name: 'Weather alerts for my crops' })).toHaveFocus()
  })

  it('keeps the card and says so when hiding fails', async () => {
    dismissStatus = 500
    renderAlerts()
    await userEvent.click(await hideButton())

    const card = (await screen.findByText('Risk of heavy rain: Fri 25 Dec')).closest('li')
    expect(await within(card as HTMLElement).findByRole('alert')).toHaveTextContent(
      'The alert could not be hidden',
    )
  })
})
