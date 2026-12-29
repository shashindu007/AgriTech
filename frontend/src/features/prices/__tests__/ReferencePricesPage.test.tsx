import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi, type Mock } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import { useSessionStore } from '../../../stores/session'
import { comeBack } from '../../../test/comeBack'
import type { MarketPrice, PriceFilterOptions, PriceList } from '../api/queries'
import { ReferencePricesPage } from '../pages/ReferencePricesPage'
import { accessibilityProblems } from '../../../test/axe'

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

// The crops and markets the filter lists offer. The server sorts by English name.
const filterOptions: PriceFilterOptions = {
  crops: [
    { id: 3, nameEn: 'Beans', nameSi: 'බෝංචි' },
    { id: 4, nameEn: 'Carrot' },
  ],
  markets: [
    { id: 2, name: 'Dambulla DEC', districtId: 5 },
    { id: 7, name: 'Meegoda DEC', districtId: 1 },
  ],
}

/** Answers the price list requests. The filter lists are answered separately below. */
let fetchMock: Mock

beforeEach(() => {
  fetchMock = vi.fn()
  // The trend chart (ATC-049) has its own tests; here it gets an empty answer
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) =>
    String(path).includes('/filter-options')
      ? json(200, filterOptions)
      : String(path).includes('/trend')
        ? json(200, { minimumPoints: 3, series: [] })
        : (fetchMock(path, init) as Promise<Response>),
  )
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

/** Opens the page at an address, for example "/prices?cropId=3". Returns the router. */
function renderPage(path = '/prices') {
  // No retries, so error tests do not wait
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: '/prices', element: <ReferencePricesPage /> }], {
    initialEntries: [path],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

/** Finds text in the price list, not in the filter lists (crop names are in both) */
const inList = { ignore: 'script, style, option' }

/** The crop list, once its choices have arrived from the server */
async function cropSelect() {
  const select = screen.getByLabelText('Crop')
  await waitFor(() => expect(select).toBeEnabled())
  return select
}

/** The path of the n-th price list request (0 = first) */
const requestedPath = (call: number) => String(fetchMock.mock.calls[call][0])

describe('Reference prices page', () => {
  it('says the prices are reference prices, not offers', async () => {
    fetchMock.mockResolvedValue(json(200, list([beans])))
    renderPage()

    expect(screen.getByRole('heading', { level: 1, name: 'Reference prices' })).toBeInTheDocument()
    expect(screen.getByText(/A reference price, not an offer/)).toBeInTheDocument()
    await screen.findByText('Beans', inList)
    expect(document.body.textContent).not.toMatch(/live|real-time/i)
    expect(await accessibilityProblems()).toEqual([])
  })

  it('labels every date card as reference prices, never as an asking price or offer', async () => {
    fetchMock.mockResolvedValue(json(200, list([beans, carrot])))
    renderPage()

    await screen.findByText('Beans', inList)
    // Two report dates, so two cards. Find each card by its date, and check it says what its
    // prices are
    for (const date of ['Wed 14 Oct', 'Tue 13 Oct']) {
      const card = screen.getByRole('heading', { name: date }).closest('section') as HTMLElement
      expect(within(card).getByText('Reference price')).toBeInTheDocument()
    }
    expect(screen.getAllByText('Reference price')).toHaveLength(2)
    expect(screen.queryByText('Asking price')).not.toBeInTheDocument()
    expect(screen.queryByText('Buyer offer')).not.toBeInTheDocument()
  })

  it('shows a loading message until the prices arrive', async () => {
    fetchMock.mockResolvedValue(json(200, list([beans])))
    renderPage()

    expect(screen.getByRole('status')).toHaveTextContent('Loading reference prices…')
    await screen.findByText('Beans', inList)
  })

  it('shows crop, market, price type, price, range, date and source', async () => {
    fetchMock.mockResolvedValue(json(200, list([beans])))
    renderPage()

    const row = (await screen.findByText('Beans', inList)).closest('li') as HTMLElement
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

    await screen.findByText('Beans', inList)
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

    await screen.findByText('Beans', inList)
    expect(screen.queryByText('Old price')).not.toBeInTheDocument()
  })

  it('shows the year for a report from another year', async () => {
    fetchMock.mockResolvedValue(json(200, list([{ ...beans, reportDate: '2025-10-14' }])))
    renderPage()

    await screen.findByText('Beans', inList)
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

    const row = (await screen.findByText('Beans', inList)).closest('li') as HTMLElement
    expect(row).toHaveTextContent('Rs 380 /bunch')
  })

  it('puts each report date in its own group, newest first', async () => {
    fetchMock.mockResolvedValue(json(200, list([beans, carrot])))
    renderPage()

    await screen.findByText('Beans', inList)
    // Only the date cards; the price trend card has a heading too
    const dates = screen
      .getAllByRole('heading', { level: 2 })
      .map((heading) => heading.textContent)
      .filter((text) => text !== 'Price trend')
    expect(dates).toEqual(['Wed 14 Oct', 'Tue 13 Oct'])
    const tuesday = screen.getByRole('list', { name: 'Prices reported on Tue 13 Oct' })
    expect(within(tuesday).getByText('Carrot')).toBeInTheDocument()
  })

  it('shows the range as the price when there is no average', async () => {
    fetchMock.mockResolvedValue(json(200, list([carrot])))
    renderPage()

    const row = (await screen.findByText('Carrot', inList)).closest('li') as HTMLElement
    expect(row).toHaveTextContent('Rs 280 – 300 /kg')
    expect(row).toHaveTextContent('Dambulla DEC · Retail')
    expect(row).not.toHaveTextContent('Lowest to highest')
  })

  it('uses the Sinhala crop name and text in Sinhala', async () => {
    usePreferencesStore.setState({ language: 'si' })
    fetchMock.mockResolvedValue(json(200, list([beans, carrot])))
    renderPage()

    expect(await screen.findByText('බෝංචි', inList)).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 1, name: 'යොමු මිල ගණන්' })).toBeInTheDocument()
    // No Sinhala name yet: English is shown, never a made-up translation
    expect(screen.getByText('Carrot', inList)).toBeInTheDocument()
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

    expect(await screen.findByText('Beans', inList)).toBeInTheDocument()
  })

  it('keeps the prices, with the time, when a reload fails (ATC-103)', async () => {
    fetchMock.mockResolvedValueOnce(json(200, list([beans])))
    renderPage()
    await screen.findByText('Beans', inList)

    fetchMock.mockResolvedValue(json(503, { code: 'SERVICE_UNAVAILABLE' }))
    vi.setSystemTime(new Date(2026, 9, 15, 11, 0))
    comeBack()

    expect(await screen.findByText(/You see what was loaded on Thu 15 Oct/)).toBeInTheDocument()
    expect(screen.getByText('Beans', inList)).toBeInTheDocument()
    expect(screen.queryByText('Prices could not be loaded')).not.toBeInTheDocument()

    // A new filter was never loaded: prices of the old filter would be wrong
    await userEvent.selectOptions(await cropSelect(), 'Carrot')
    expect(await screen.findByRole('alert')).toHaveTextContent('Prices could not be loaded')
    expect(screen.queryByText('Beans', inList)).not.toBeInTheDocument()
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

    await screen.findByText('Beans', inList)
    expect(screen.getByText('Page 1 of 2')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled()

    await userEvent.click(screen.getByRole('button', { name: 'Next' }))
    expect(await screen.findByText('Carrot', inList)).toBeInTheDocument()
    expect(screen.getByText('Page 2 of 2')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled()
    expect(requestedPath(1)).toBe('/api/prices/market-prices?page=1&size=20')

    await userEvent.click(screen.getByRole('button', { name: 'Previous' }))
    expect(await screen.findByText('Beans', inList)).toBeInTheDocument()
  })
})

describe('Price update labels', () => {
  it('says when the prices were last updated, in Sri Lanka time', async () => {
    fetchMock.mockResolvedValue(json(200, list([beans], { lastUpdatedAt: '2026-10-14T05:00:00Z' })))
    renderPage()

    await screen.findByText('Beans', inList)
    const line = screen.getByText(/Last updated:/)
    expect(line).toHaveTextContent('Last updated: Wed 14 Oct, 10:30 am')
    expect(within(line).getByText('Wed 14 Oct, 10:30 am')).toHaveAttribute(
      'dateTime',
      '2026-10-14T05:00:00Z',
    )
    expect(document.body.textContent).not.toMatch(/live|real-time/i)
  })

  it('shows no last-updated line when the server does not send a time', async () => {
    fetchMock.mockResolvedValue(json(200, list([beans])))
    renderPage()

    await screen.findByText('Beans', inList)
    expect(screen.queryByText(/Last updated/)).not.toBeInTheDocument()
  })

  it('says how often the source updates, also when it has no fixed schedule', async () => {
    const typedIn = {
      ...beans,
      id: 5,
      source: { code: 'ADMIN_MANUAL', name: 'Manual', updateFrequency: null },
    } as unknown as MarketPrice
    fetchMock.mockResolvedValue(json(200, list([typedIn])))
    renderPage()

    await screen.findByText('Beans', inList)
    expect(screen.getByText('Verified report · no fixed schedule')).toBeInTheDocument()
  })

  it('shows the Sinhala labels', async () => {
    usePreferencesStore.setState({ language: 'si' })
    fetchMock.mockResolvedValue(json(200, list([beans], { lastUpdatedAt: '2026-10-14T05:00:00Z' })))
    renderPage()

    await screen.findByText('බෝංචි', inList)
    // Dates and times look the same in every language (docs/rules/frontend.md)
    expect(screen.getByText(/අවසන් වරට යාවත්කාලීන කළේ:/)).toHaveTextContent('Wed 14 Oct, 10:30 am')
  })
})

describe('Price filters', () => {
  it('offers only the crops and markets the server sends, with "All" first', async () => {
    fetchMock.mockResolvedValue(json(200, list([beans])))
    renderPage()

    const crop = await cropSelect()
    expect(
      within(crop)
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual(['All crops', 'Beans', 'Carrot'])
    const market = screen.getByLabelText('Market')
    expect(
      within(market)
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual(['All markets', 'Dambulla DEC', 'Meegoda DEC'])
    const priceType = screen.getByLabelText('Price type')
    expect(
      within(priceType)
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual(['All price types', 'Wholesale', 'Retail', 'Farm gate'])
    // Nothing chosen yet: "All" is selected
    expect(crop).toHaveValue('')
    expect(market).toHaveValue('')
    expect(priceType).toHaveValue('')
    // Nothing to clear yet
    expect(screen.queryByRole('button', { name: 'Clear filters' })).not.toBeInTheDocument()
  })

  it('shows crop names in Sinhala, sorted in Sinhala', async () => {
    usePreferencesStore.setState({ language: 'si' })
    fetchMock.mockResolvedValue(json(200, list([beans])))
    renderPage()

    const crop = screen.getByLabelText('බෝගය')
    await waitFor(() => expect(crop).toBeEnabled())
    const names = within(crop)
      .getAllByRole('option')
      .map((option) => option.textContent)
    // No Sinhala name for Carrot yet, so it stays in English (never a made-up translation)
    expect(names).toContain('බෝංචි')
    expect(names).toContain('Carrot')
  })

  it('asks the server for the chosen crop and keeps it in the page address', async () => {
    fetchMock.mockImplementation(async () => json(200, list([beans])))
    const router = renderPage()

    await userEvent.selectOptions(await cropSelect(), 'Carrot')

    await waitFor(() =>
      expect(requestedPath(fetchMock.mock.calls.length - 1)).toBe(
        '/api/prices/market-prices?page=0&size=20&cropId=4',
      ),
    )
    expect(router.state.location.search).toBe('?cropId=4')
    expect(screen.getByRole('button', { name: 'Clear filters' })).toBeInTheDocument()
  })

  it('opens a shared link with its filters already chosen', async () => {
    fetchMock.mockImplementation(async () => json(200, list([carrot])))
    renderPage('/prices?cropId=4&marketId=2&priceType=RETAIL&from=2026-10-01&to=2026-10-14')

    await screen.findByText('Carrot', inList)
    expect(requestedPath(0)).toBe(
      '/api/prices/market-prices?page=0&size=20&cropId=4&marketId=2&priceType=RETAIL&from=2026-10-01&to=2026-10-14',
    )
    expect(await cropSelect()).toHaveValue('4')
    expect(screen.getByLabelText('Market')).toHaveValue('2')
    expect(screen.getByLabelText('Price type')).toHaveValue('RETAIL')
    expect(screen.getByLabelText('From')).toHaveValue('2026-10-01')
    expect(screen.getByLabelText('To')).toHaveValue('2026-10-14')
  })

  it('opens the price alerts of a farmer with the same filters (ATC-052)', async () => {
    const signIn = (role: string) =>
      useSessionStore.getState().signIn('token', { id: 1, fullName: 'Test Person', roles: [role] })
    fetchMock.mockImplementation(async () => json(200, list([beans])))
    signIn('BUYER')
    renderPage('/prices?cropId=3')
    await screen.findByText('Beans', inList)
    expect(screen.queryByRole('link', { name: 'Price alerts' })).not.toBeInTheDocument()

    act(() => signIn('FARMER'))
    expect(screen.getByRole('link', { name: 'Price alerts' })).toHaveAttribute(
      'href',
      '/prices/alerts?cropId=3',
    )
    act(() => useSessionStore.getState().clear())
  })

  it('ignores broken values in the address instead of showing an error', async () => {
    fetchMock.mockImplementation(async () => json(200, list([beans])))
    renderPage('/prices?cropId=abc&marketId=0&priceType=CHEAP&from=2026-13-01&to=14-10-2026')

    await screen.findByText('Beans', inList)
    expect(requestedPath(0)).toBe('/api/prices/market-prices?page=0&size=20')
  })

  it('filters by price type and dates', async () => {
    fetchMock.mockImplementation(async () => json(200, list([carrot])))
    renderPage()
    await screen.findByText('Carrot', inList)

    await userEvent.selectOptions(screen.getByLabelText('Price type'), 'Retail')
    fireEvent.change(screen.getByLabelText('From'), { target: { value: '2026-10-01' } })
    fireEvent.change(screen.getByLabelText('To'), { target: { value: '2026-10-14' } })

    await waitFor(() =>
      expect(requestedPath(fetchMock.mock.calls.length - 1)).toBe(
        '/api/prices/market-prices?page=0&size=20&priceType=RETAIL&from=2026-10-01&to=2026-10-14',
      ),
    )
  })

  it('starts again at page 1 when a filter changes', async () => {
    fetchMock.mockImplementation(async (path: string) =>
      path.includes('page=1')
        ? json(200, list([carrot], { page: 1, totalItems: 21, totalPages: 2 }))
        : json(200, list([beans], { totalItems: 21, totalPages: 2 })),
    )
    renderPage()
    await screen.findByText('Beans', inList)
    await userEvent.click(screen.getByRole('button', { name: 'Next' }))
    expect(await screen.findByText('Page 2 of 2')).toBeInTheDocument()

    await userEvent.selectOptions(await cropSelect(), 'Beans')

    await waitFor(() =>
      expect(requestedPath(fetchMock.mock.calls.length - 1)).toBe(
        '/api/prices/market-prices?page=0&size=20&cropId=3',
      ),
    )
    expect(await screen.findByText('Page 1 of 2')).toBeInTheDocument()
  })

  it('does not bring back an old page when the filters go back to earlier ones', async () => {
    fetchMock.mockImplementation(async (path: string) =>
      path.includes('page=1')
        ? json(200, list([carrot], { page: 1, totalItems: 21, totalPages: 2 }))
        : json(200, list([beans], { totalItems: 21, totalPages: 2 })),
    )
    renderPage()
    await screen.findByText('Beans', inList)
    await userEvent.click(screen.getByRole('button', { name: 'Next' }))
    expect(await screen.findByText('Page 2 of 2')).toBeInTheDocument()
    await userEvent.selectOptions(await cropSelect(), 'Beans')
    expect(await screen.findByText('Page 1 of 2')).toBeInTheDocument()

    // Back to "no filters", where the user was on page 2 before
    await userEvent.click(screen.getByRole('button', { name: 'Clear filters' }))

    await waitFor(() =>
      expect(requestedPath(fetchMock.mock.calls.length - 1)).toBe(
        '/api/prices/market-prices?page=0&size=20',
      ),
    )
    expect(screen.getByText('Page 1 of 2')).toBeInTheDocument()
  })

  it('removes a crop or market from the link that is not in the filter lists', async () => {
    fetchMock.mockImplementation(async () => json(200, list([carrot])))
    // Crop 999 and market 888 have no prices (old or edited link); the price type is fine
    const router = renderPage('/prices?cropId=999&marketId=888&priceType=RETAIL')

    // Both are removed in one step; the other filter stays
    await waitFor(() => expect(router.state.location.search).toBe('?priceType=RETAIL'))
    expect(await cropSelect()).toHaveValue('')
    expect(screen.getByLabelText('Market')).toHaveValue('')
    await waitFor(() =>
      expect(requestedPath(fetchMock.mock.calls.length - 1)).toBe(
        '/api/prices/market-prices?page=0&size=20&priceType=RETAIL',
      ),
    )
  })

  it('says why crop and market cannot be chosen when their lists fail to load', async () => {
    fetchMock.mockImplementation(async () => json(200, list([beans])))
    vi.stubGlobal('fetch', async (path: string, init?: RequestInit) =>
      String(path).includes('/filter-options')
        ? json(500, { title: 'Server error' })
        : (fetchMock(path, init) as Promise<Response>),
    )
    renderPage()

    const crop = screen.getByLabelText('Crop')
    await waitFor(() =>
      expect(crop).toHaveAccessibleDescription(
        'Crops and markets could not be loaded. Reload the page to try again.',
      ),
    )
    expect(crop).toBeDisabled()
    expect(screen.getByLabelText('Market')).toBeDisabled()
    // The prices and the other filters still work
    expect(await screen.findByText('Beans', inList)).toBeInTheDocument()
    expect(screen.getByLabelText('Price type')).toBeEnabled()
  })

  it('says when nothing matches the filters and clears them', async () => {
    fetchMock.mockImplementation(async (path: string) =>
      path.includes('cropId') ? json(200, list([], { totalPages: 0 })) : json(200, list([beans])),
    )
    const router = renderPage('/prices?cropId=4')

    expect(await screen.findByText('No prices match these filters')).toBeInTheDocument()
    // Different from "no prices at all"
    expect(screen.queryByText('No reference prices yet')).not.toBeInTheDocument()

    // One "Clear filters" in the panel and one in the message; the message's is the last
    const clearButtons = screen.getAllByRole('button', { name: 'Clear filters' })
    await userEvent.click(clearButtons[clearButtons.length - 1])

    expect(await screen.findByText('Beans', inList)).toBeInTheDocument()
    expect(router.state.location.search).toBe('')
    expect(await cropSelect()).toHaveValue('')
  })

  it('asks for dates the right way round and sends no request for wrong ones', async () => {
    fetchMock.mockImplementation(async () => json(200, list([beans])))
    renderPage('/prices?from=2026-10-14&to=2026-10-01')

    expect(await screen.findByText('Check the dates')).toBeInTheDocument()
    expect(screen.getByLabelText('To')).toHaveAccessibleDescription(
      "Choose a 'To' date on or after the 'From' date.",
    )
    expect(fetchMock).not.toHaveBeenCalled()
  })
})
