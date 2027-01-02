import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi, type Mock } from 'vitest'
import { useSessionStore } from '../../../stores/session'
import { WeatherPage } from '../pages/WeatherPage'

// Made-up farm with small plots
const districts = [
  { id: 4, nameEn: 'Kandy', nameSi: 'මහනුවර', active: true },
  { id: 6, nameEn: 'Nuwara Eliya', nameSi: 'නුවරඑළිය', active: true },
]
const farms = [
  { id: 1, name: 'Hill Farm', districtId: 6, plotCount: 2 },
  { id: 2, name: 'Low Farm', districtId: 4, plotCount: 1 },
]
const plot = (id: number, farmId: number, name: string) => ({ id, farmId, name })
let plots: unknown[]

const forecast = (place: unknown, districtId: number | null = 6) => ({
  districtId,
  place,
  source: 'OPEN_METEO',
  fetchedAt: '2026-12-29T00:30:00Z',
  stale: false,
  days: [{ date: '2026-12-29', tempMaxC: 20.5 }],
})
const own = (id: number, name: string) => ({ kind: 'PLOT', plotId: id, plotName: name })

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })
let forecastMock: Mock
let farmsMock: Mock
const warningCalls: string[] = []

beforeEach(() => {
  // Dates show the year when it is not this year, so "today" is fixed
  vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-12-29T06:00:00Z') })
  plots = [plot(7, 1, 'Plot 1'), plot(8, 1, 'Plot 2'), plot(9, 2, 'Plot 1')]
  warningCalls.length = 0
  farmsMock = vi.fn(async () => json(200, farms))
  forecastMock = vi.fn(async () => json(200, forecast(own(7, 'Plot 1'))))
  vi.stubGlobal('fetch', async (path: string, options?: RequestInit) => {
    if (path.includes('/districts')) return json(200, districts)
    if (path === '/api/weather/alerts') return json(200, [])
    if (path === '/api/farms/farms') return farmsMock() as Promise<Response>
    if (path === '/api/farms/plots') return json(200, plots)
    if (path.includes('/warnings')) {
      warningCalls.push(path)
      return json(200, [])
    }
    return forecastMock(path, options?.body) as Promise<Response>
  })
  signInAs('FARMER')
})

afterEach(() => {
  vi.useRealTimers()
  useSessionStore.getState().clear()
  vi.unstubAllGlobals()
})

function signInAs(role: string) {
  useSessionStore.getState().signIn('token', { id: 1, roles: [role] } as never)
}

function renderPage(path = '/weather') {
  const router = createMemoryRouter([{ path: '/weather', element: <WeatherPage /> }], {
    initialEntries: [path],
  })
  render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

const chooser = () => screen.findByLabelText('Weather for')
const heading = (name: string) => screen.findByRole('heading', { name })

describe('The place of the weather (ATC-031)', () => {
  it('shows the first plot at once, with the warnings of its district', async () => {
    renderPage()

    expect(await heading('Forecast for Plot 1')).toBeInTheDocument()
    expect(await heading('Tue 29 Dec')).toBeInTheDocument()
    expect(forecastMock).toHaveBeenCalledWith('/api/weather/forecast/plots/7', undefined)
    expect(warningCalls).toEqual(['/api/weather/warnings?districtId=6'])
    expect(screen.queryByText('This forecast is for another place')).not.toBeInTheDocument()
  })

  it('names the farm of each plot and keeps the chosen plot in the address', async () => {
    const router = renderPage()
    const options = within(await chooser())
    await waitFor(() => expect(options.getByText('Plot 1 (Low Farm)')).toBeInTheDocument())

    await userEvent.selectOptions(await chooser(), 'Plot 1 (Low Farm)')

    expect(router.state.location.search).toBe('?plotId=9')
    await waitFor(() =>
      expect(forecastMock).toHaveBeenCalledWith('/api/weather/forecast/plots/9', undefined),
    )
  })

  it('says when the place of another plot on the farm is used', async () => {
    const place = { ...own(8, 'Plot 2'), kind: 'FARM_PLOT', locationPlotName: 'Plot 1' }
    forecastMock.mockResolvedValue(json(200, forecast(place)))
    renderPage('/weather?plotId=8')

    expect(await screen.findByText(/forecast for Plot 1, on the same farm/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Add the place on My farm' })).toHaveAttribute(
      'href',
      '/farm',
    )
  })

  it('says when it is only the forecast of the town', async () => {
    const place = { ...own(7, 'Plot 1'), kind: 'DISTRICT_TOWN' }
    forecastMock.mockResolvedValue(json(200, forecast(place)))
    renderPage()

    expect(await screen.findByText(/forecast for Nuwara Eliya town/)).toBeInTheDocument()
  })

  it('still shows the place and the warnings when the forecast is down', async () => {
    forecastMock.mockResolvedValue(json(503, { code: 'SERVICE_UNAVAILABLE' }))
    renderPage()

    expect(await screen.findByRole('alert')).toHaveTextContent('not available now')
    expect(await heading('Forecast for Plot 1')).toBeInTheDocument()
    expect(warningCalls).toEqual(['/api/weather/warnings?districtId=6'])
  })

  it('shows a place on the map without putting it in the address', async () => {
    forecastMock.mockImplementation(async (path: string) =>
      json(200, path.includes('map') ? forecast({ kind: 'MAP_POINT' }, null) : forecast(null)),
    )
    const router = renderPage()
    await userEvent.selectOptions(await chooser(), 'A place on the map')
    const show = screen.getByRole('button', { name: 'Show the weather here' })
    forecastMock.mockClear()

    await userEvent.type(screen.getByLabelText('Latitude'), '80.6')
    await userEvent.type(screen.getByLabelText('Longitude'), '80.64')
    await userEvent.click(show)
    expect(screen.getByText('Enter a latitude in Sri Lanka, from 5.8 to 9.95.')).toBeInTheDocument()
    expect(forecastMock).not.toHaveBeenCalled()

    await userEvent.clear(screen.getByLabelText('Latitude'))
    await userEvent.type(screen.getByLabelText('Latitude'), '7.29')
    await userEvent.click(show)

    expect(await heading('Forecast for the place you chose on the map')).toBeInTheDocument()
    expect(await heading('Tue 29 Dec')).toBeInTheDocument()
    expect(forecastMock).toHaveBeenCalledOnce()
    expect(forecastMock).toHaveBeenCalledWith(
      '/api/weather/forecast/map-point',
      JSON.stringify({ latitude: 7.29, longitude: 80.64 }),
    )
    expect(router.state.location.search).toBe('?place=map')
    // The district is not known, so it is not guessed
    expect(screen.getByText(/Choose a district to see the official/)).toBeInTheDocument()
  })

  it('explains too many map places without blaming the internet', async () => {
    renderPage('/weather?place=map')
    forecastMock.mockResolvedValue(json(429, { code: 'TOO_MANY_REQUESTS' }))
    await userEvent.type(await screen.findByLabelText('Latitude'), '7.29')
    await userEvent.type(screen.getByLabelText('Longitude'), '80.64')
    await userEvent.click(screen.getByRole('button', { name: 'Show the weather here' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Try again in an hour')
  })

  it('lets a farmer without plots choose a district', async () => {
    plots = []
    renderPage()

    expect(await screen.findByLabelText('District')).toBeInTheDocument()
    expect(within(await chooser()).queryByRole('group')).not.toBeInTheDocument()
    expect(forecastMock).not.toHaveBeenCalled()
  })

  it('does not ask for plots of an administrator', async () => {
    signInAs('ADMIN')
    renderPage()

    expect(await screen.findByLabelText('District')).toBeInTheDocument()
    expect(farmsMock).not.toHaveBeenCalled()
  })
})
