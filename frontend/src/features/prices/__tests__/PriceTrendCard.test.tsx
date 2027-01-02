import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi, type Mock } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import { comeBack } from '../../../test/comeBack'
import type { PriceFilterOptions, PriceFilters } from '../api/queries'
import type { PriceTrend, PriceTrendSeries } from '../api/trendQueries'
import { PriceTrendCard } from '../components/PriceTrendCard'

// Made-up prices only (docs/rules/README.md: never invent real prices)
const filterOptions: PriceFilterOptions = {
  crops: [{ id: 3, nameEn: 'Beans', nameSi: 'බෝංචි' }],
  markets: [{ id: 2, name: 'Dambulla DEC', districtId: 5 }],
}

const chosen: PriceFilters = { cropId: 3, marketId: 2, priceType: 'WHOLESALE' }

function line(extra: Partial<PriceTrendSeries> = {}): PriceTrendSeries {
  return {
    unit: { code: 'KG', nameEn: 'Kilogram' },
    source: { code: 'HARTI', name: 'HARTI', updateFrequency: 'DAILY' },
    enoughHistory: true,
    points: [
      { reportDate: '2026-11-08', priceAvgLkr: 340, priceMinLkr: 320, priceMaxLkr: 360 },
      { reportDate: '2026-11-09', priceAvgLkr: 350 },
      { reportDate: '2026-11-18', priceAvgLkr: 380, afterGap: true },
    ],
    ...extra,
  }
}

function trend(series: PriceTrendSeries[]): PriceTrend {
  return { from: '2026-05-23', to: '2026-11-18', minimumPoints: 3, series }
}

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
  })
}

/** Answers the trend requests. The filter lists are answered separately below. */
let trendMock: Mock

// The chart is loaded lazily. Load the chart library once here, so the first test that shows
// a chart does not time out while the library loads.
beforeAll(async () => {
  await import('../components/PriceTrendChart')
}, 30_000)

beforeEach(() => {
  // Dates show the year when it is not this year, so "today" is fixed
  vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-11-20T06:00:00Z') })
  trendMock = vi.fn()
  vi.stubGlobal('fetch', async (path: string) =>
    String(path).includes('/filter-options')
      ? json(200, filterOptions)
      : (trendMock(path) as Promise<Response>),
  )
  // jsdom has no ResizeObserver; the chart only needs it to follow the screen width
  vi.stubGlobal(
    'ResizeObserver',
    class {
      observe() {}
      unobserve() {}
      disconnect() {}
    },
  )
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

function renderCard(filters: PriceFilters = chosen, datesBackwards = false) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <PriceTrendCard filters={filters} datesBackwards={datesBackwards} />
    </QueryClientProvider>,
  )
}

describe('Price trend card', () => {
  it('asks for a crop, market and price type before showing a trend', () => {
    renderCard({ cropId: 3 })

    expect(screen.getByRole('heading', { name: 'Price trend' })).toBeInTheDocument()
    expect(screen.getByText(/Choose a crop, a market and a price type/)).toBeInTheDocument()
    expect(trendMock).not.toHaveBeenCalled()
  })

  it('asks the server for the chosen crop, market, price type and dates', async () => {
    trendMock.mockResolvedValue(json(200, trend([line()])))
    renderCard({ ...chosen, from: '2026-11-01' })

    await screen.findByRole('img')
    expect(trendMock).toHaveBeenCalledWith(
      '/api/prices/market-prices/trend?cropId=3&marketId=2&priceType=WHOLESALE&from=2026-11-01',
    )
  })

  it('draws the chart with its unit and dates, and says what it shows in words', async () => {
    trendMock.mockResolvedValue(json(200, trend([line()])))
    renderCard()

    const chart = await screen.findByRole('img')
    expect(chart).toHaveAccessibleName(
      'Beans · Dambulla DEC · Wholesale · average price in Rs per kg. 3 reports, ' +
        'from Rs 340 on Sun 8 Nov to Rs 380 on Wed 18 Nov.',
    )
    expect(
      screen.getByText('Beans · Dambulla DEC · Wholesale · average price in Rs per kg'),
    ).toBeInTheDocument()
    expect(screen.getByText(/Reports from Sat 23 May to Wed 18 Nov/)).toBeInTheDocument()
    expect(screen.getByText(/A break in the line means there was no report/)).toBeInTheDocument()
    expect(document.body.textContent).not.toMatch(/live|real-time/i)
  })

  it('also shows the prices as a table, newest first, with the range', async () => {
    trendMock.mockResolvedValue(json(200, trend([line()])))
    renderCard()

    await screen.findByRole('img')
    await userEvent.click(screen.getByText('Show the prices as a table'))

    const rows = within(screen.getByRole('table')).getAllByRole('row')
    expect(rows[1]).toHaveTextContent('Wed 18 Nov')
    expect(rows[1]).toHaveTextContent('Rs 380')
    expect(rows[3]).toHaveTextContent('Sun 8 Nov')
    expect(rows[3]).toHaveTextContent('Rs 320 – Rs 360')
  })

  it('shows no chart until there is enough verified history, and says why', async () => {
    const short = line({
      enoughHistory: false,
      points: [
        { reportDate: '2026-11-08', priceAvgLkr: 340 },
        { reportDate: '2026-11-09', priceAvgLkr: 350 },
      ],
    })
    trendMock.mockResolvedValue(json(200, trend([short])))
    renderCard()

    expect(
      await screen.findByText(/2 report dates have an average price, and a trend needs at least 3/),
    ).toBeInTheDocument()
    expect(screen.queryByRole('img')).not.toBeInTheDocument()
  })

  it('shows one line at a time and lets the user pick another variety or source', async () => {
    const green = line({ varietyName: 'Green' })
    const report = line({
      source: { code: 'ADMIN_MANUAL', name: 'Verified report' },
      enoughHistory: false,
      points: [{ reportDate: '2026-11-08', priceAvgLkr: 355 }],
    })
    trendMock.mockResolvedValue(json(200, trend([green, report])))
    renderCard()

    await screen.findByRole('img')
    const picker = screen.getByLabelText('Variety and source')
    expect(picker).toHaveDisplayValue('Green · HARTI')

    await userEvent.selectOptions(picker, 'Verified report')

    expect(await screen.findByText(/1 report dates have an average price/)).toBeInTheDocument()
    expect(screen.queryByRole('img')).not.toBeInTheDocument()
  })

  it('names the unit when the same variety and source are reported in two units', async () => {
    const warn = vi.spyOn(console, 'error').mockImplementation(() => {})
    const perKg = line({ varietyName: 'Green' })
    const perBag = line({ varietyName: 'Green', unit: { code: 'BAG', nameEn: 'Bag' } })
    trendMock.mockResolvedValue(json(200, trend([perKg, perBag])))
    renderCard()

    await screen.findByRole('img')
    const picker = screen.getByLabelText('Variety and source')
    const names = within(picker)
      .getAllByRole('option')
      .map((option) => option.textContent)
    expect(names).toEqual(['Green · HARTI · kg', 'Green · HARTI · Bag'])
    // Two options with one key make React warn
    expect(warn).not.toHaveBeenCalledWith(expect.stringContaining('same key'), expect.anything())
    warn.mockRestore()
  })

  it('uses the names the server sends when the website has no text for them', async () => {
    const other = line({
      source: { code: 'OTHER', name: 'District office' },
      unit: { code: 'BAG' },
      enoughHistory: false,
      points: [{ reportDate: '2026-11-08', priceAvgLkr: 900 }],
    })
    trendMock.mockResolvedValue(json(200, { series: [other] }))
    renderCard({ cropId: 99, marketId: 2, priceType: 'WHOLESALE' })

    // An unknown crop leaves no empty "·"; the unit code stands in for its name
    expect(
      await screen.findByText('Dambulla DEC · Wholesale · average price in Rs per BAG'),
    ).toBeInTheDocument()
    expect(screen.getByText(/^District office ·/)).toBeInTheDocument()
    // No dates from the server: no date line. No minimum from the server: 3 is used.
    expect(screen.queryByText(/Reports from/)).not.toBeInTheDocument()
    expect(screen.getByText(/a trend needs at least 3/)).toBeInTheDocument()
  })

  it('says so when there are no prices for this choice', async () => {
    trendMock.mockResolvedValue(json(200, { minimumPoints: 3, series: [] }))
    renderCard()

    expect(
      await screen.findByText(/There are no reference prices for this crop/),
    ).toBeInTheDocument()
  })

  it('offers to try again when the trend cannot be loaded', async () => {
    trendMock.mockResolvedValueOnce(json(500, { status: 500, code: 'INTERNAL_ERROR' }))
    trendMock.mockResolvedValueOnce(json(200, trend([line()])))
    renderCard()

    expect(await screen.findByText('The price trend could not be loaded')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByRole('img')).toBeInTheDocument()
  })

  it('keeps the chart when a reload fails (ATC-103)', async () => {
    trendMock.mockResolvedValueOnce(json(200, trend([line()])))
    trendMock.mockResolvedValue(json(503, { code: 'SERVICE_UNAVAILABLE' }))
    renderCard()
    await screen.findByRole('img')

    // Later, so that the trend is not new any more
    vi.useFakeTimers({ toFake: ['Date'], now: Date.now() + 24 * 60 * 60 * 1000 })
    comeBack()

    expect(await screen.findByText('This may be out of date')).toBeInTheDocument()
    expect(screen.getByRole('img')).toBeInTheDocument()
  })

  it('stays away while the dates are the wrong way round', () => {
    renderCard(chosen, true)

    expect(screen.queryByRole('heading', { name: 'Price trend' })).not.toBeInTheDocument()
    expect(trendMock).not.toHaveBeenCalled()
  })

  it('is shown in Sinhala when the screen is in Sinhala', async () => {
    usePreferencesStore.setState({ language: 'si' })
    trendMock.mockResolvedValue(json(200, trend([line()])))
    renderCard()

    expect(screen.getByRole('heading', { name: 'මිල ප්‍රවණතාව' })).toBeInTheDocument()
    await screen.findByRole('img')
    // The heading, and again in the hidden table caption
    expect(screen.getAllByText(/බෝංචි · Dambulla DEC/).length).toBeGreaterThan(0)
  })
})
