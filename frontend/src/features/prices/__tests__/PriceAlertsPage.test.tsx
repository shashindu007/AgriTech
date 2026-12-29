import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import { accessibilityProblems } from '../../../test/axe'
import type { PriceAlert } from '../api/alertQueries'
import type { MarketPrice } from '../api/queries'
import { PriceAlertsPage } from '../pages/PriceAlertsPage'

// Made-up crops, markets and prices only (docs/rules/README.md)
const beans = { id: 3, nameEn: 'Test beans', nameSi: 'පරීක්ෂණ බෝංචි' }
const market = { id: 2, name: 'Test Market A', districtId: 5 }
const kilogram = { id: 1, code: 'KG', nameEn: 'Kilogram', kind: 'WEIGHT' }

const waiting: PriceAlert = {
  id: 17,
  crop: beans,
  market,
  priceType: 'WHOLESALE',
  unit: { code: 'KG', nameEn: 'Kilogram' },
  direction: 'AT_OR_ABOVE',
  targetPriceLkr: 350,
  active: true,
  reachedAt: null,
}
// The server sends null for any market
const reached = {
  ...waiting,
  id: 18,
  crop: { id: 4, nameEn: 'Test carrot' },
  market: null,
  direction: 'AT_OR_BELOW',
  targetPriceLkr: 120.5,
  active: false,
  reachedAt: '2026-10-14T04:30:00Z',
} as unknown as PriceAlert
const latest: MarketPrice = {
  id: 1,
  crop: beans,
  market,
  priceType: 'WHOLESALE',
  unit: { code: 'KG', nameEn: 'Kilogram' },
  priceAvgLkr: 380,
  reportDate: '2026-10-14',
  source: { code: 'HARTI', name: 'HARTI', updateFrequency: 'DAILY' },
}

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

let alerts: PriceAlert[]
let prices: MarketPrice[]
let requests: { method: string; path: string; body: unknown }[]
let listStatus: number
let choicesStatus: number
let answer: () => Response

beforeEach(() => {
  alerts = [waiting, reached]
  prices = [latest]
  requests = []
  listStatus = 200
  choicesStatus = 200
  answer = () => json(200, waiting)
  // The day after the test report, so it is new. Only Date is faked.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-10-15T04:00:00Z'))
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    const address = String(path)
    if (method !== 'GET') {
      const body = init?.body ? (JSON.parse(String(init.body)) as unknown) : undefined
      requests.push({ method, path: address, body })
      return answer()
    }
    if (address === '/api/prices/alerts') return json(listStatus, alerts)
    if (address.startsWith('/api/prices/market-prices?')) {
      return json(200, { items: prices, totalPages: 1 })
    }
    if (choicesStatus !== 200) return json(choicesStatus, { status: choicesStatus })
    if (address === '/api/crops/crops') return json(200, [beans, reached.crop])
    if (address === '/api/shared/units') {
      return json(200, [
        kilogram,
        { id: 2, code: 'PIECE', nameEn: 'Piece', kind: 'COUNT' },
        { id: 3, code: 'ACRE', nameEn: 'Acre', kind: 'AREA' },
      ])
    }
    return json(200, { crops: [beans], markets: [market] })
  })
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
  act(() => usePreferencesStore.setState({ language: 'en' }))
})

function renderPage(path = '/prices/alerts') {
  const router = createMemoryRouter([{ path: '/prices/alerts', element: <PriceAlertsPage /> }], {
    initialEntries: [path],
  })
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

const click = (name: string) => userEvent.click(screen.getByRole('button', { name }))

/** The card with this title, for example "Reached". */
async function card(name: string) {
  const heading = await screen.findByRole('heading', { name })
  return within(heading.closest('section') as HTMLElement)
}

async function openNewForm(path?: string) {
  renderPage(path)
  await userEvent.click(await screen.findByRole('button', { name: 'Add a price alert' }))
  await screen.findByLabelText('Crop')
}

describe('My price alerts (ATC-052)', () => {
  it('shows what waits for a report and what was reached', async () => {
    renderPage()

    const open = await card('Waiting for a report')
    expect(open.getByText('Test beans')).toBeInTheDocument()
    expect(open.getByText('Wholesale · Test Market A')).toBeInTheDocument()
    expect(open.getByText('Rs 350 /kg or more')).toBeInTheDocument()
    expect(open.getByRole('link', { name: 'See the reference prices' })).toHaveAttribute(
      'href',
      '/prices?cropId=3&priceType=WHOLESALE&marketId=2',
    )
    expect(open.queryByRole('button', { name: 'Switch on again' })).not.toBeInTheDocument()

    const done = await card('Reached')
    expect(done.getByText('Wholesale · Any market')).toBeInTheDocument()
    expect(done.getByText('Rs 120.50 /kg or less')).toBeInTheDocument()
    expect(done.getByText('Reached on Wed 14 Oct, 10:00 am')).toBeInTheDocument()

    expect(screen.getByText(/These are reference prices, not offers/)).toBeInTheDocument()
    expect(document.body.textContent).not.toMatch(/live|guarantee/i)
    expect(await accessibilityProblems()).toEqual([])
  })

  it('points at the alert of a notification, or says that it is gone', async () => {
    const scrolled = vi.fn()
    Element.prototype.scrollIntoView = scrolled
    renderPage('/prices/alerts?alert=18')
    await card('Reached')
    expect(scrolled).toHaveBeenCalledOnce()
    expect(scrolled.mock.contexts[0]).toHaveTextContent('Test carrot')
    cleanup()

    renderPage('/prices/alerts?alert=99')
    expect(await screen.findByText(/not in your list any more/)).toBeInTheDocument()
  })

  it('starts a new alert with the filters of the prices page, and shows the latest price', async () => {
    await openNewForm('/prices/alerts?cropId=3&marketId=2&priceType=WHOLESALE&from=2026-10-01')

    expect(screen.getByLabelText('Crop')).toHaveValue('3')
    expect(screen.getByLabelText('Market')).toHaveValue('2')
    expect(screen.getByLabelText('Price type')).toHaveValue('WHOLESALE')
    const unit = screen.getByLabelText('Unit')
    expect(unit).toHaveValue('1')
    // A price is never for an area
    expect(within(unit).queryByRole('option', { name: 'Acre' })).not.toBeInTheDocument()
    expect(await screen.findByText('Latest reference price: Rs 380 /kg')).toBeInTheDocument()
    expect(
      screen.getByText('Test Market A · Wed 14 Oct · HARTI · updated daily'),
    ).toBeInTheDocument()
    expect(await accessibilityProblems()).toEqual([])

    const price = screen.getByLabelText('My price (Rs)')
    await userEvent.type(price, '380')
    expect(screen.getByText(/already reaches your price/)).toBeInTheDocument()
    await userEvent.type(price, '.50')
    expect(screen.queryByText(/already reaches your price/)).not.toBeInTheDocument()
    await click('Save alert')

    expect(await screen.findByText('The price alert is saved')).toBeInTheDocument()
    expect(requests).toEqual([
      {
        method: 'POST',
        path: '/api/prices/alerts',
        body: {
          cropId: 3,
          marketId: 2,
          priceType: 'WHOLESALE',
          unitId: 1,
          direction: 'AT_OR_ABOVE',
          targetPriceLkr: 380.5,
        },
      },
    ])
    expect(screen.queryByLabelText('Crop')).not.toBeInTheDocument()
  })

  it('leaves out a crop or market that cannot be chosen, and says what is missing', async () => {
    await openNewForm('/prices/alerts?cropId=99&marketId=99')
    expect(screen.getByLabelText('Crop')).toHaveValue('')
    expect(screen.getByLabelText('Market')).toHaveValue('')
    await click('Save alert')

    expect(await screen.findByText('Choose a crop.')).toBeInTheDocument()
    expect(screen.getByText('Choose a price type.')).toBeInTheDocument()
    expect(screen.getByText('Enter your price.')).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it('waits for any market when none is chosen', async () => {
    await openNewForm('/prices/alerts?cropId=3&priceType=RETAIL')
    await userEvent.type(screen.getByLabelText('My price (Rs)'), '350')
    await click('Save alert')

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(requests[0].body).toMatchObject({ cropId: 3, marketId: null, priceType: 'RETAIL' })
  })

  it('says so when the reports use another unit, or when there is no report', async () => {
    prices = [{ ...latest, unit: { code: 'PIECE', nameEn: 'Piece' } }]
    await openNewForm('/prices/alerts?cropId=3&priceType=WHOLESALE')
    expect(
      await screen.findByText('The latest reports use another unit: piece.'),
    ).toBeInTheDocument()

    prices = []
    await userEvent.selectOptions(screen.getByLabelText('Price type'), 'Retail')
    expect(
      await screen.findByText('There is no reference price to compare yet.'),
    ).toBeInTheDocument()
  })

  it('changes only the target of a saved alert', async () => {
    renderPage()
    await userEvent.click(
      (await card('Waiting for a report')).getByRole('button', { name: 'Change' }),
    )

    const price = await screen.findByLabelText('My price (Rs)')
    expect(price).toHaveValue('350')
    expect(screen.queryByLabelText('Crop')).not.toBeInTheDocument()
    // The form shows which alert it is; the list has only the other one
    expect(screen.queryByRole('heading', { name: 'Waiting for a report' })).not.toBeInTheDocument()
    expect((await card('Change the price alert')).getByText('Test beans')).toBeInTheDocument()

    await userEvent.selectOptions(
      screen.getByLabelText('Tell me when the reference price is'),
      'My price or less',
    )
    await userEvent.clear(price)
    await userEvent.type(price, '300')
    await click('Save alert')

    expect(await screen.findByText('The new price is saved')).toBeInTheDocument()
    expect(requests).toEqual([
      {
        method: 'PUT',
        path: '/api/prices/alerts/17',
        body: { direction: 'AT_OR_BELOW', targetPriceLkr: 300 },
      },
    ])
  })

  it('keeps the typed form and says why the server refused it', async () => {
    answer = () => json(409, { code: 'CONFLICT' })
    await openNewForm('/prices/alerts?cropId=3&priceType=WHOLESALE')
    await userEvent.type(screen.getByLabelText('My price (Rs)'), '350')
    await click('Save alert')
    expect(await screen.findByText(/already have an active alert/)).toBeInTheDocument()
    expect(screen.getByLabelText('My price (Rs)')).toHaveValue('350')

    // A crop that was deactivated in the meantime
    answer = () => json(400, { code: 'VALIDATION_FAILED', errors: [{ field: 'cropId' }] })
    await click('Save alert')
    expect(await screen.findByText(/did not accept this value/)).toBeInTheDocument()
    expect(screen.getByLabelText('Crop')).toHaveFocus()
  })

  it('switches a reached alert on again', async () => {
    renderPage()
    const done = await card('Reached')
    alerts = [waiting, { ...reached, active: true }]
    await userEvent.click(done.getByRole('button', { name: 'Switch on again' }))

    expect(await screen.findByText('The price alert is on again')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Reached' })).not.toBeInTheDocument()
    expect(requests).toEqual([
      { method: 'POST', path: '/api/prices/alerts/18/reactivate', body: undefined },
    ])
  })

  it('asks before it removes an alert', async () => {
    answer = () => new Response(null, { status: 204 })
    renderPage()
    const open = await card('Waiting for a report')
    await userEvent.click(open.getByRole('button', { name: 'Remove' }))
    await userEvent.click(open.getByRole('button', { name: 'Keep it' }))
    expect(requests).toEqual([])

    await userEvent.click(open.getByRole('button', { name: 'Remove' }))
    alerts = [reached]
    await userEvent.click(open.getByRole('button', { name: 'Yes, remove' }))
    expect(await screen.findByText('The price alert was removed')).toBeInTheDocument()
    expect(screen.queryByText('Test beans')).not.toBeInTheDocument()
    expect(requests).toEqual([{ method: 'DELETE', path: '/api/prices/alerts/17', body: undefined }])
  })

  it('says so when an alert cannot be switched on, and keeps it', async () => {
    answer = () => json(409, { code: 'CONFLICT' })
    renderPage()
    await userEvent.click((await card('Reached')).getByRole('button', { name: 'Switch on again' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('or 20 active alerts')
    expect((await card('Reached')).getByText('Test carrot')).toBeInTheDocument()
  })

  it('moves the focus to the form and back to the button', async () => {
    alerts = []
    renderPage()
    expect(await screen.findByText('No price alerts yet')).toBeInTheDocument()
    await click('Add a price alert')
    const heading = await screen.findByRole('heading', { name: 'New price alert' })
    expect(document.activeElement).toContainElement(heading)

    await userEvent.click(await screen.findByRole('button', { name: 'Cancel' }))
    expect(screen.getByRole('button', { name: 'Add a price alert' })).toHaveFocus()
  })

  it('can try again when the choices or the alerts cannot be loaded', async () => {
    choicesStatus = 500
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Add a price alert' }))
    expect(await screen.findByText(/markets and units could not be loaded/)).toBeInTheDocument()
    choicesStatus = 200
    await click('Try again')
    expect(await screen.findByLabelText('Crop')).toBeInTheDocument()
    cleanup()

    listStatus = 500
    renderPage()
    expect(await screen.findByText('Your price alerts could not be loaded')).toBeInTheDocument()
    expect(screen.queryByText('No price alerts yet')).not.toBeInTheDocument()
    listStatus = 200
    await click('Try again')
    expect(await screen.findByText('Test beans')).toBeInTheDocument()
  })

  it('is only for farmers', async () => {
    listStatus = 403
    renderPage()

    expect(await screen.findByText('Sign in as a farmer')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Add a price alert' })).not.toBeInTheDocument()
  })

  it('shows the page in Sinhala', async () => {
    act(() => usePreferencesStore.setState({ language: 'si' }))
    renderPage()

    expect(await screen.findByText('පරීක්ෂණ බෝංචි')).toBeInTheDocument()
    expect(screen.getByText('Rs 350 /kg හෝ ඊට වැඩි')).toBeInTheDocument()
    // No Sinhala name yet: English, never a made-up translation
    expect(screen.getByText('Test carrot')).toBeInTheDocument()
  })
})
