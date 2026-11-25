import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi, type Mock } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import type { MarketPrice, PriceList } from '../api/queries'
import { ReferencePricesPage } from '../pages/ReferencePricesPage'

const beans: MarketPrice = {
  id: 1,
  crop: { id: 3, nameEn: 'Beans', nameSi: 'බෝංචි' },
  varietyName: 'Green',
  market: { id: 2, name: 'Dambulla DEC', districtId: 5 },
  priceType: 'WHOLESALE',
  unit: { code: 'KG', nameEn: 'Kilogram' },
  priceMinLkr: 360,
  priceMaxLkr: 400,
  priceAvgLkr: 380,
  reportDate: '2026-10-14',
  source: { code: 'HARTI', name: 'HARTI', updateFrequency: 'DAILY' },
  updatedAt: '2026-10-14T04:30:00Z',
}

// No average, only a range; the server sends null for missing values
const carrot = {
  ...beans,
  id: 2,
  crop: { id: 4, nameEn: 'Carrot' },
  varietyName: null,
  priceType: 'RETAIL',
  priceMinLkr: 280,
  priceMaxLkr: 300,
  priceAvgLkr: null,
  reportDate: '2026-10-13',
} as unknown as MarketPrice

function list(items: MarketPrice[], extra: Partial<PriceList> = {}): PriceList {
  return { items, page: 0, size: 20, totalItems: items.length, totalPages: 1, ...extra }
}

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
  })
}

let fetchMock: Mock

beforeEach(() => {
  fetchMock = vi.fn()
  vi.stubGlobal('fetch', fetchMock)
  vi.stubGlobal('scrollTo', vi.fn())
  // "Today" is the day after the test reports, so they are new. Only Date is faked, so
  // timers still run for TanStack Query and userEvent.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 9, 15, 9, 0))
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

function renderPage() {
  // No retries, so error tests do not wait
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ReferencePricesPage />
    </QueryClientProvider>,
  )
}

/** The path of the n-th request (0 = first) */
const requestedPath = (call: number) => String(fetchMock.mock.calls[call][0])

describe('Reference prices page', () => {
  it('says the prices are reference prices, not offers', async () => {
    fetchMock.mockResolvedValue(json(200, list([beans])))
    renderPage()

    expect(screen.getByRole('heading', { level: 1, name: 'Reference prices' })).toBeInTheDocument()
    expect(screen.getByText(/A reference price, not an offer/)).toBeInTheDocument()
    await screen.findByText('Beans')
    expect(document.body.textContent).not.toMatch(/live|real-time/i)
  })

  it('shows a loading message until the prices arrive', async () => {
    fetchMock.mockResolvedValue(json(200, list([beans])))
    renderPage()

    expect(screen.getByRole('status')).toHaveTextContent('Loading reference prices…')
    await screen.findByText('Beans')
  })

  it('shows crop, market, price type, price, range, date and source', async () => {
    fetchMock.mockResolvedValue(json(200, list([beans])))
    renderPage()

    const row = (await screen.findByText('Beans')).closest('li') as HTMLElement
    expect(row).toHaveTextContent('Green')
    expect(row).toHaveTextContent('Dambulla DEC · Wholesale')
    expect(row).toHaveTextContent('Rs 380 /kg')
    expect(row).toHaveTextContent('Lowest to highest: Rs 360 – 400')
    expect(screen.getByRole('heading', { name: 'Wed 14 Oct' })).toBeInTheDocument()
    expect(screen.getByText('HARTI · updated daily')).toBeInTheDocument()
    expect(screen.queryByText('Old price')).not.toBeInTheDocument()
    expect(requestedPath(0)).toBe('/api/prices/market-prices?page=0&size=20')
  })

  it('labels an old report as old', async () => {
    // A daily source with no new report for more than a week
    vi.setSystemTime(new Date(2026, 9, 22, 9, 0))
    fetchMock.mockResolvedValue(json(200, list([beans])))
    renderPage()

    await screen.findByText('Beans')
    expect(screen.getByText('Old price')).toBeInTheDocument()
  })

  it('does not call a weekly report old after one week', async () => {
    vi.setSystemTime(new Date(2026, 9, 22, 9, 0))
    const weekly = {
      ...beans,
      source: { code: 'ADMIN_MANUAL', name: 'Manual', updateFrequency: 'WEEKLY' },
    } as MarketPrice
    fetchMock.mockResolvedValue(json(200, list([weekly])))
    renderPage()

    await screen.findByText('Beans')
    expect(screen.queryByText('Old price')).not.toBeInTheDocument()
  })

  it('shows the year for a report from another year', async () => {
    fetchMock.mockResolvedValue(json(200, list([{ ...beans, reportDate: '2025-10-14' }])))
    renderPage()

    await screen.findByText('Beans')
    expect(screen.getByRole('heading', { name: 'Tue 14 Oct 2025' })).toBeInTheDocument()
    expect(screen.getByText('Old price')).toBeInTheDocument()
  })

  it('uses the server name for a unit the page does not know', async () => {
    const bunch = {
      ...beans,
      unit: { code: 'BUNCH', nameEn: 'bunch', nameSi: 'මිටිය' },
    } as unknown as MarketPrice
    fetchMock.mockResolvedValue(json(200, list([bunch])))
    renderPage()

    const row = (await screen.findByText('Beans')).closest('li') as HTMLElement
    expect(row).toHaveTextContent('Rs 380 /bunch')
  })

  it('puts each report date in its own group, newest first', async () => {
    fetchMock.mockResolvedValue(json(200, list([beans, carrot])))
    renderPage()

    await screen.findByText('Beans')
    const dates = screen.getAllByRole('heading', { level: 3 }).map((heading) => heading.textContent)
    expect(dates).toEqual(['Wed 14 Oct', 'Tue 13 Oct'])
    const tuesday = screen.getByRole('list', { name: 'Prices reported on Tue 13 Oct' })
    expect(within(tuesday).getByText('Carrot')).toBeInTheDocument()
  })

  it('shows the range as the price when there is no average', async () => {
    fetchMock.mockResolvedValue(json(200, list([carrot])))
    renderPage()

    const row = (await screen.findByText('Carrot')).closest('li') as HTMLElement
    expect(row).toHaveTextContent('Rs 280 – 300 /kg')
    expect(row).toHaveTextContent('Dambulla DEC · Retail')
    expect(row).not.toHaveTextContent('Lowest to highest')
  })

  it('uses the Sinhala crop name and text in Sinhala', async () => {
    usePreferencesStore.setState({ language: 'si' })
    fetchMock.mockResolvedValue(json(200, list([beans, carrot])))
    renderPage()

    expect(await screen.findByText('බෝංචි')).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 1, name: 'යොමු මිල ගණන්' })).toBeInTheDocument()
    // No Sinhala name yet: English is shown, never a made-up translation
    expect(screen.getByText('Carrot')).toBeInTheDocument()
  })

  it('explains when there are no prices yet', async () => {
    fetchMock.mockResolvedValue(json(200, list([], { totalPages: 0 })))
    renderPage()

    expect(await screen.findByText('No reference prices yet')).toBeInTheDocument()
    expect(screen.queryByRole('navigation', { name: 'Price pages' })).not.toBeInTheDocument()
  })

  it('shows an error with "Try again" that loads the prices again', async () => {
    fetchMock.mockResolvedValueOnce(json(500, { title: 'Server error' }))
    fetchMock.mockResolvedValueOnce(json(200, list([beans])))
    renderPage()

    expect(await screen.findByRole('alert')).toHaveTextContent('Prices could not be loaded')
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByText('Beans')).toBeInTheDocument()
  })

  it('asks the user to sign in when the server says no access', async () => {
    fetchMock.mockResolvedValue(json(403, { code: 'FORBIDDEN' }))
    renderPage()

    expect(await screen.findByRole('alert')).toHaveTextContent('Sign in to see prices')
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
  })

  it('moves between pages with Next and Previous', async () => {
    fetchMock.mockImplementation(async (path: string) =>
      path.includes('page=1')
        ? json(200, list([carrot], { page: 1, totalItems: 21, totalPages: 2 }))
        : json(200, list([beans], { totalItems: 21, totalPages: 2 })),
    )
    renderPage()

    await screen.findByText('Beans')
    expect(screen.getByText('Page 1 of 2')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled()

    await userEvent.click(screen.getByRole('button', { name: 'Next' }))
    expect(await screen.findByText('Carrot')).toBeInTheDocument()
    expect(screen.getByText('Page 2 of 2')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled()
    expect(requestedPath(1)).toBe('/api/prices/market-prices?page=1&size=20')

    await userEvent.click(screen.getByRole('button', { name: 'Previous' }))
    expect(await screen.findByText('Beans')).toBeInTheDocument()
  })
})
