import { onlineManager, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi, type Mock } from 'vitest'
import i18n from '../../../i18n'
import { usePreferencesStore } from '../../../stores/preferences'
import { comeBack } from '../../../test/comeBack'
import type { Forecast, WeatherWarning } from '../api/queries'
import { WeatherPage } from '../pages/WeatherPage'
import { accessibilityProblems } from '../../../test/axe'

const districts = [
  { id: 4, nameEn: 'Kandy', nameSi: 'මහනුවර', active: true },
  { id: 6, nameEn: 'Nuwara Eliya', nameSi: 'නුවරඑළිය', active: true },
]

// Made-up weather. The server sends null for a value the source does not give.
const forecast = {
  districtId: 4,
  source: 'OPEN_METEO',
  fetchedAt: '2026-12-20T00:30:00Z',
  stale: false,
  days: [
    {
      date: '2026-12-20',
      tempMinC: 20.7,
      tempMaxC: 25.3,
      rainMm: 0,
      rainProbabilityPct: 75,
      windKmh: 10.4,
      humidityPct: 89,
    },
    {
      date: '2026-12-21',
      tempMinC: 20.6,
      tempMaxC: 24.2,
      rainMm: null,
      rainProbabilityPct: 69,
      windKmh: null,
      humidityPct: 94,
    },
  ],
} as unknown as Forecast

// A made-up warning
const warning = {
  id: 1,
  source: 'DEPT_OF_METEOROLOGY',
  severity: 'WARNING',
  titleEn: 'Heavy rain',
  titleSi: 'තද වැසි',
  messageEn: 'Test message.',
  messageSi: 'පරීක්ෂණ පණිවිඩය.',
  sourceUrl: 'https://example.com/warning',
  issuedAt: '2026-12-20T03:30:00Z',
  validUntil: '2026-12-21T03:30:00Z',
} satisfies WeatherWarning

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status })
}

/** Answers the forecast requests. The district list is always there. */
let forecastMock: Mock
/** Answers the official warning requests: none, unless a test says otherwise. */
let warningsMock: Mock

beforeEach(() => {
  forecastMock = vi.fn(async () => json(200, forecast))
  warningsMock = vi.fn(async () => json(200, []))
  vi.stubGlobal('fetch', async (path: string) => {
    if (path.includes('/districts')) return json(200, districts)
    // Tested in CropAlerts.test.tsx
    if (path === '/api/weather/alerts') return json(200, [])
    return (
      path.includes('/warnings') ? warningsMock(path) : forecastMock(path)
    ) as Promise<Response>
  })
  // 20 Dec, 10:00 in Sri Lanka. Only Date is faked, so timers still run.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-20T04:30:00Z'))
})

afterEach(() => {
  onlineManager.setOnline(true)
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

function renderPage(path = '/weather?districtId=4') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: '/weather', element: <WeatherPage /> }], {
    initialEntries: [path],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

/** The card of one day */
async function dayCard(date: string) {
  const heading = await screen.findByRole('heading', { name: date })
  return within(heading.closest('section') as HTMLElement)
}

/** The text beside a label, for example "25.3 °C" for "Highest temperature" */
const valueOf = (card: ReturnType<typeof within>, label: string) =>
  card.getByText(label).nextElementSibling?.textContent

describe('Weather page', () => {
  it('asks for a district first, and requests nothing until one is chosen', async () => {
    renderPage('/weather')

    expect(await screen.findByText('Choose a district')).toBeInTheDocument()
    expect(forecastMock).not.toHaveBeenCalled()
  })

  it('shows the forecast of the chosen district and keeps it in the address', async () => {
    const router = renderPage('/weather')
    const select = screen.getByLabelText('District')
    await waitFor(() => expect(select).toBeEnabled())

    await userEvent.selectOptions(select, 'Nuwara Eliya')

    expect(
      await screen.findByRole('heading', { name: 'Forecast for Nuwara Eliya town' }),
    ).toBeInTheDocument()
    expect(forecastMock).toHaveBeenCalledWith('/api/weather/forecast?districtId=6')
    expect(router.state.location.search).toBe('?districtId=6')
  })

  it('shows every value with its unit', async () => {
    renderPage()

    const today = await dayCard('Sun 20 Dec')
    expect(today.getByText('Today')).toBeInTheDocument()
    expect(valueOf(today, 'Highest temperature')).toBe('25.3 °C')
    expect(valueOf(today, 'Lowest temperature')).toBe('20.7 °C')
    // A real 0 is a forecast of no rain, not a missing value
    expect(valueOf(today, 'Rain in the day')).toBe('0 mm')
    expect(valueOf(today, 'Chance of rain')).toBe('75 %')
    expect(valueOf(today, 'Strongest wind')).toBe('10.4 km/h')
    expect(valueOf(today, 'Average humidity')).toBe('89 %')
    expect(await accessibilityProblems()).toEqual([])
  })

  it('says "Not available" for a missing value, never 0', async () => {
    renderPage()

    const monday = await dayCard('Mon 21 Dec')
    expect(monday.queryByText('Today')).not.toBeInTheDocument()
    expect(valueOf(monday, 'Rain in the day')).toBe('Not available')
    expect(valueOf(monday, 'Strongest wind')).toBe('Not available')
  })

  it('shows the period, the update time, the source and that it is an estimate', async () => {
    renderPage()

    expect(await screen.findByText(/Sun 20 Dec to Mon 21 Dec/)).toHaveTextContent(
      /an estimate, not a certainty/,
    )
    expect(screen.getByText('Sun 20 Dec, 6:00 am')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Weather data by Open-Meteo.com' })).toHaveAttribute(
      'href',
      'https://open-meteo.com/',
    )
    expect(screen.queryByText('This is an old forecast')).not.toBeInTheDocument()
  })

  it('marks an old forecast', async () => {
    forecastMock.mockResolvedValue(json(200, { ...forecast, stale: true }))
    renderPage()

    expect(await screen.findByText('This is an old forecast')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Sun 20 Dec' })).toBeInTheDocument()
  })

  it('keeps the forecast, with its time, when a reload fails (ATC-103)', async () => {
    renderPage()
    await screen.findByRole('heading', { name: 'Sun 20 Dec' })

    forecastMock.mockResolvedValue(json(503, { code: 'SERVICE_UNAVAILABLE' }))
    vi.setSystemTime(new Date('2026-12-20T08:30:00Z'))
    comeBack()

    expect(await screen.findByText(/loaded on Sun 20 Dec, 10:00 am/)).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Sun 20 Dec' })).toBeInTheDocument()
  })

  it('takes the forecast away when the user is signed out meanwhile', async () => {
    renderPage()
    await screen.findByRole('heading', { name: 'Sun 20 Dec' })

    forecastMock.mockResolvedValue(json(401, { code: 'UNAUTHENTICATED' }))
    vi.setSystemTime(new Date('2026-12-20T08:30:00Z'))
    comeBack()

    expect(await screen.findByRole('alert')).toHaveTextContent('Sign in to see the weather')
    expect(screen.queryByRole('heading', { name: 'Sun 20 Dec' })).not.toBeInTheDocument()
  })

  it('explains when the weather service is down, and can try again', async () => {
    forecastMock.mockResolvedValueOnce(json(503, { code: 'SERVICE_UNAVAILABLE' }))
    renderPage()

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'The weather service is not available now',
    )
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByRole('heading', { name: 'Sun 20 Dec' })).toBeInTheDocument()
  })

  it('blames the connection only when our server could not be reached', async () => {
    forecastMock.mockRejectedValue(new TypeError('Failed to fetch'))
    renderPage()

    expect(await screen.findByRole('alert')).toHaveTextContent('Check your internet connection')
  })

  it('asks a user without access to sign in, with no retry', async () => {
    forecastMock.mockResolvedValue(json(403, { code: 'FORBIDDEN' }))
    renderPage()

    expect(await screen.findByRole('alert')).toHaveTextContent('Sign in to see the weather')
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
  })

  it('treats an unknown district in the address as not chosen', async () => {
    renderPage('/weather?districtId=99')

    expect(await screen.findByText('Choose a district')).toBeInTheDocument()
    expect(forecastMock).not.toHaveBeenCalled()
  })

  it('shows Sinhala text and district names', async () => {
    usePreferencesStore.getState().setLanguage('si')
    renderPage()

    expect(
      await screen.findByRole('heading', { name: 'මහනුවර නගරය සඳහා අනාවැකිය' }),
    ).toBeInTheDocument()
  })
})

describe('Official warnings (ATC-035)', () => {
  const banner = () => within(screen.getByRole('region', { name: 'Official warnings' }))

  it('shows a warning with its severity, source, issue time and end', async () => {
    warningsMock.mockResolvedValue(json(200, [warning]))
    renderPage()

    expect(await screen.findByText('Warning: Heavy rain')).toBeInTheDocument()
    expect(warningsMock).toHaveBeenCalledWith('/api/weather/warnings?districtId=4')
    expect(banner().getByText('Test message.')).toBeInTheDocument()
    expect(banner().getByText('Source: Department of Meteorology')).toBeInTheDocument()
    expect(banner().getByText('Sun 20 Dec, 9:00 am')).toBeInTheDocument()
    expect(banner().getByText('Mon 21 Dec, 9:00 am')).toBeInTheDocument()
    expect(banner().getByRole('link', { name: 'Official page' })).toHaveAttribute(
      'href',
      'https://example.com/warning',
    )
  })

  it('says that none is entered, and never that it is safe', async () => {
    renderPage()

    expect(await screen.findByText(/No official warnings are entered/)).toBeInTheDocument()
    expect(banner().queryByText(/safe/i)).not.toBeInTheDocument()
  })

  it('says clearly when warnings cannot be loaded, and can try again', async () => {
    warningsMock.mockResolvedValueOnce(json(500, {}))
    warningsMock.mockResolvedValueOnce(json(200, [warning]))
    renderPage()

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Official warnings could not be loaded',
    )
    expect(screen.queryByText(/No official warnings are entered/)).not.toBeInTheDocument()
    // The forecast does not depend on the warnings
    expect(await screen.findByRole('heading', { name: 'Sun 20 Dec' })).toBeInTheDocument()

    await userEvent.click(banner().getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('Warning: Heavy rain')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('says so when the phone is offline, instead of loading for ever', async () => {
    renderPage('/weather')
    const select = screen.getByLabelText('District')
    await waitFor(() => expect(select).toBeEnabled())
    act(() => onlineManager.setOnline(false))
    warningsMock.mockRejectedValue(new TypeError('Failed to fetch'))

    await userEvent.selectOptions(select, 'Kandy')

    expect(await screen.findByText('Official warnings could not be loaded')).toBeInTheDocument()
    expect(screen.queryByText('Loading official warnings…')).not.toBeInTheDocument()
  })

  it('takes back "no warnings" when an open page goes offline, and asks again when online', async () => {
    vi.useFakeTimers({ toFake: ['Date', 'setInterval', 'clearInterval'] })
    renderPage()
    expect(await screen.findByText(/No official warnings are entered/)).toBeInTheDocument()

    act(() => onlineManager.setOnline(false))
    warningsMock.mockRejectedValue(new TypeError('Failed to fetch'))
    await act(() => vi.advanceTimersByTimeAsync(5 * 60 * 1000))

    expect(await screen.findByText('Official warnings could not be loaded')).toBeInTheDocument()
    expect(screen.queryByText(/No official warnings are entered/)).not.toBeInTheDocument()

    warningsMock.mockResolvedValue(json(200, [warning]))
    act(() => onlineManager.setOnline(true))
    expect(await screen.findByText('Warning: Heavy rain')).toBeInTheDocument()
  })

  it('still shows warnings when the forecast is down', async () => {
    forecastMock.mockResolvedValue(json(503, { code: 'SERVICE_UNAVAILABLE' }))
    warningsMock.mockResolvedValue(json(200, [warning]))
    renderPage()

    expect(await screen.findByText('Warning: Heavy rain')).toBeInTheDocument()
    expect(await screen.findByText('The weather service is not available now')).toBeInTheDocument()
  })

  it('shows the Sinhala text in Sinhala', async () => {
    usePreferencesStore.getState().setLanguage('si')
    warningsMock.mockResolvedValue(json(200, [warning]))
    renderPage()

    expect(await screen.findByText('අනතුරු ඇඟවීම: තද වැසි')).toBeInTheDocument()
    expect(screen.getByText('පරීක්ෂණ පණිවිඩය.')).toBeInTheDocument()
  })

  it('shows the English text in Tamil, and says it is not translated', async () => {
    await i18n.changeLanguage('ta')
    warningsMock.mockResolvedValue(json(200, [warning]))
    renderPage()

    expect(await screen.findByText('Not yet available in Tamil')).toBeInTheDocument()
    expect(screen.getByText('Test message.')).toHaveAttribute('lang', 'en')
    await i18n.changeLanguage('en')
  })
})
