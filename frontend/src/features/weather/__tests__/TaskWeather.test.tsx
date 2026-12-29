import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi, type Mock } from 'vitest'
import { TaskWeather } from '../components/TaskWeather'
import { taskDay } from '../components/taskDay'

// Made-up weather, one day per date. The highest temperature tells the days apart.
const day = (date: string, tempMaxC: number) => ({
  date,
  tempMaxC,
  rainProbabilityPct: 80,
  rainMm: 22.5,
  windKmh: null,
})
const forecast = {
  districtId: 4,
  place: { kind: 'PLOT', plotId: 7, plotName: 'North Field', locationPlotName: null },
  fetchedAt: '2026-12-24T03:30:00Z',
  stale: false,
  days: [day('2026-12-24', 24), day('2026-12-25', 25), day('2026-12-28', 28)],
}

let forecastMock: Mock

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

beforeEach(() => {
  forecastMock = vi.fn(async () => json(200, forecast))
  vi.stubGlobal('fetch', async (path: string) =>
    path.includes('/districts')
      ? json(200, [{ id: 4, nameEn: 'Kandy', nameSi: 'මහනුවර', active: true }])
      : forecastMock(path),
  )
  // Thu 24 Dec, 10:00 in Sri Lanka. Only Date is faked, so timers still run.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-24T04:30:00Z'))
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

function renderTasks(...dueAt: string[]) {
  render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <MemoryRouter>
        {dueAt.map((time) => (
          <TaskWeather key={time} plotId={7} dueAt={time} />
        ))}
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('The day of a task', () => {
  const now = new Date('2026-12-24T04:30:00Z')

  it.each([
    // 00:10 and 23:50 in Sri Lanka on 25 Dec; the first one is still 24 Dec in UTC
    ['2026-12-24T18:40:00Z', '2026-12-25', false, false],
    ['2026-12-25T18:20:00Z', '2026-12-25', false, false],
    // Earlier today is not another day
    ['2026-12-24T00:30:00Z', '2026-12-24', false, false],
    ['2026-12-20T00:30:00Z', '2026-12-24', true, false],
    ['2026-12-26T00:30:00Z', '2026-12-26', false, false],
    ['2026-12-27T00:30:00Z', '2026-12-27', false, true],
    ['2026-12-30T00:30:00Z', '2026-12-30', false, true],
    ['2026-12-31T00:30:00Z', null, false, true],
  ])('%s gives %s', (dueAt, date, late, canChange) => {
    expect(taskDay(dueAt, now)).toEqual({ date, late, canChange })
  })
})

describe('Weather beside a task (ATC-037)', () => {
  it('shows the values of the day of the task, with the period, place, source and time', async () => {
    renderTasks('2026-12-25T00:30:00Z')

    expect(await screen.findByText('Forecast for the whole day: Fri 25 Dec')).toBeInTheDocument()
    expect(screen.getByText('80 %')).toBeInTheDocument()
    expect(screen.getByText('22.5 mm')).toBeInTheDocument()
    expect(screen.getByText('25 °C')).toBeInTheDocument()
    // The source gave no wind: never 0
    expect(screen.getByText('Not available')).toBeInTheDocument()
    expect(await screen.findByText(/This is for the area of North Field/)).toHaveTextContent(
      /an estimate/,
    )
    expect(screen.queryByText(/can still change/)).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Open-Meteo/ })).toBeInTheDocument()
    expect(screen.getByText('Thu 24 Dec, 9:00 am')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'See all 7 days' })).toHaveAttribute(
      'href',
      '/weather?plotId=7',
    )
  })

  it('names the place that is really used (ATC-031)', async () => {
    const other = { kind: 'FARM_PLOT', plotId: 7, plotName: 'North Field', locationPlotName: 'Hut' }
    forecastMock.mockImplementation(async () => json(200, { ...forecast, place: other }))
    renderTasks('2026-12-25T00:30:00Z')
    expect(await screen.findByText(/This is for the area of Hut/)).toBeInTheDocument()
    cleanup()

    const town = { kind: 'DISTRICT_TOWN', plotId: 7, plotName: 'North Field' }
    forecastMock.mockImplementation(async () => json(200, { ...forecast, place: town }))
    renderTasks('2026-12-25T00:30:00Z')
    expect(await screen.findByText(/This is for Kandy town/)).toBeInTheDocument()
  })

  it("shows today's forecast for late work, and says so", async () => {
    renderTasks('2026-12-20T00:30:00Z')

    expect(await screen.findByText('Forecast for the whole day: Thu 24 Dec')).toBeInTheDocument()
    expect(screen.getByText(/This work is late/)).toBeInTheDocument()
    expect(screen.getByText('24 °C')).toBeInTheDocument()
  })

  it('asks once for all tasks on a plot, and says when a day can still change', async () => {
    renderTasks('2026-12-25T00:30:00Z', '2026-12-28T00:30:00Z')

    expect(await screen.findByText('28 °C')).toBeInTheDocument()
    expect(screen.getAllByText(/can still change/)).toHaveLength(1)
    expect(forecastMock).toHaveBeenCalledOnce()
  })

  it('asks nothing for a day that is too far ahead', () => {
    renderTasks('2027-01-20T00:30:00Z')

    expect(screen.getByText(/comes 6 days before it/)).toBeInTheDocument()
    expect(forecastMock).not.toHaveBeenCalled()
  })

  it('marks an old forecast', async () => {
    forecastMock.mockImplementation(async () => json(200, { ...forecast, stale: true }))
    renderTasks('2026-12-25T00:30:00Z')

    expect(await screen.findByText('Old forecast')).toBeInTheDocument()
    expect(screen.getByText(/the weather may have changed/)).toBeInTheDocument()
  })

  it('says that a day is missing instead of showing another one', async () => {
    renderTasks('2026-12-26T00:30:00Z')

    expect(await screen.findByText(/no forecast for this day now/)).toBeInTheDocument()
    expect(screen.queryByText('25 °C')).not.toBeInTheDocument()
  })

  it('says in one line that the weather could not be loaded', async () => {
    forecastMock.mockImplementation(async () => json(503, { status: 503 }))
    renderTasks('2026-12-25T00:30:00Z')

    expect(await screen.findByText(/could not be loaded now/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'See all 7 days' })).toBeInTheDocument()
  })
})
