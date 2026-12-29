import { onlineManager, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import i18n from '../../../i18n'
import { daysAfter, todayInSriLanka } from '../../../lib/format'
import type { FoundListing } from '../api/queries'
import { marketplaceRoutes } from '../routes'
import { accessibilityProblems } from '../../../test/axe'

// Made-up listing
const beans: FoundListing = {
  id: 7,
  listingKind: 'HARVESTED',
  crop: { nameEn: 'Test beans', nameSi: 'බෝංචි' },
  variety: { nameEn: 'Test green' },
  gradeCode: 'A',
  quantityAvailable: 1250.5,
  minOrderQuantity: 10,
  unit: { nameEn: 'Kilogram', nameSi: 'කිලෝග්‍රෑම්' },
  unitKind: 'WEIGHT',
  readyDate: '2020-12-20',
  district: { nameEn: 'Kandy', nameSi: 'මහනුවර' },
  askingPricePerUnit: 180.5,
  deliveryOption: 'BOTH',
  sellerVerified: false,
}
/** The farmer filled in only what is needed */
const plain = {
  ...beans,
  listingKind: 'PLANNED',
  variety: null,
  gradeCode: null,
  minOrderQuantity: null,
  askingPricePerUnit: null,
  deliveryOption: null,
}

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

/** The listings that were asked for */
let asked: string[]
let answer: () => Response | Promise<Response>
let offerAnswer: () => Response

beforeEach(() => {
  asked = []
  answer = () => json(200, beans)
  offerAnswer = () => json(409, { status: 409, code: 'CONFLICT' })
  // New Chrome versions answer with a promise
  vi.stubGlobal(
    'scrollTo',
    vi.fn(() => Promise.resolve()),
  )
  vi.stubGlobal('fetch', async (path: string, options?: RequestInit) => {
    const { pathname } = new URL(String(path), 'http://localhost')
    if (options?.method === 'POST') return offerAnswer()
    if (pathname === '/api/marketplace/listings') {
      return json(200, { items: [beans], totalItems: 1, totalPages: 1 })
    }
    if (pathname.endsWith('/offers/mine')) return json(200, [])
    if (/\/listings\/\d+$/.test(pathname)) {
      asked.push(pathname)
      return answer()
    }
    return json(404, { status: 404 })
  })
})

afterEach(async () => {
  vi.unstubAllGlobals()
  onlineManager.setOnline(true)
  await act(() => i18n.changeLanguage('en'))
})

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: 'market', children: marketplaceRoutes }], {
    initialEntries: [path],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

/** The text next to a label, for example "Kandy" for "District" */
const fact = (label: string) => screen.getByText(label).parentElement as HTMLElement
const title = () => screen.findByRole('heading', { level: 1, name: 'Test beans' })
const click = (name: string) => userEvent.click(screen.getByRole('button', { name }))

/** Loads the page again in the background, as after a lost connection */
const reload = () => {
  act(() => onlineManager.setOnline(false))
  act(() => onlineManager.setOnline(true))
}

describe('listing details (ATC-059)', () => {
  it('shows everything a buyer needs to decide', async () => {
    renderAt('/market/listings/7')

    expect(await title()).toBeInTheDocument()
    expect(asked).toEqual(['/api/marketplace/listings/7'])
    expect(screen.getByText('Harvested')).toBeInTheDocument()
    expect(screen.getByText('Test green · Grade A')).toBeInTheDocument()
    expect(fact('Available')).toHaveTextContent('1,250.5 Kilogram')
    expect(fact('Harvest date')).toHaveTextContent('20 Dec 2020')
    expect(fact('District')).toHaveTextContent('Kandy')
    expect(fact('Smallest quantity')).toHaveTextContent('10 Kilogram')
    expect(fact('Pickup or delivery')).toHaveTextContent('Buyer collects or farmer delivers')
    expect(screen.getByText('Asking price')).toBeInTheDocument()
    expect(screen.getByText('Rs 180.50')).toBeInTheDocument()
    expect(screen.getByText('for 1 Kilogram')).toBeInTheDocument()
    expect(await accessibilityProblems()).toEqual([])
  })

  it('leaves out what the farmer did not say, and marks what is not harvested yet', async () => {
    answer = () => json(200, plain)
    renderAt('/market/listings/7')
    await title()

    expect(screen.getByText('Expected, not harvested yet')).toBeInTheDocument()
    expect(fact('Expected quantity')).toHaveTextContent('1,250.5 Kilogram')
    expect(fact('Ready to collect from')).toHaveTextContent('20 Dec 2020')
    expect(screen.queryByText('Smallest quantity')).not.toBeInTheDocument()
    expect(screen.queryByText('Pickup or delivery')).not.toBeInTheDocument()
    expect(screen.queryByText('Asking price')).not.toBeInTheDocument()
  })

  it('says that the seller is not verified', async () => {
    renderAt('/market/listings/7')
    await title()

    const seller = screen.getByRole('heading', { name: 'Seller' }).closest('section')
    expect(within(seller as HTMLElement).getByText('Not verified')).toBeInTheDocument()
    expect(seller).toHaveTextContent('We have not verified this seller.')
  })

  it('shows the badge of a verified seller (ATC-060)', async () => {
    answer = () => json(200, { ...beans, sellerVerified: true })
    renderAt('/market/listings/7')
    await title()

    const seller = screen.getByRole('heading', { name: 'Seller' }).closest('section')
    expect(within(seller as HTMLElement).getByText('Verified')).toBeInTheDocument()
    expect(seller).toHaveTextContent('This does not promise quality.')
  })

  it('opens from a listing in the market, and leads back to the same search', async () => {
    const router = renderAt('/market?q=beans&districtId=4')
    await userEvent.click(await screen.findByRole('link', { name: 'See details: Test beans' }))

    expect(await title()).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/market/listings/7')
    // Not where the buyer was in the long list of the market
    expect(window.scrollTo).toHaveBeenCalledExactlyOnceWith({ top: 0 })
    await userEvent.click(screen.getByRole('link', { name: 'Back to Market' }))
    expect(router.state.location.pathname).toBe('/market')
    expect(router.state.location.search).toBe('?q=beans&districtId=4')
  })

  it('leads back to the market when the page was opened from a shared link', async () => {
    renderAt('/market/listings/7')
    await title()
    expect(screen.getByRole('link', { name: 'Back to Market' })).toHaveAttribute('href', '/market')
  })

  it('loads the listing again when an offer fails because less is left', async () => {
    renderAt('/market/listings/7')
    await title()
    await userEvent.click(await screen.findByRole('button', { name: 'Make an offer: Test beans' }))
    await userEvent.type(screen.getByLabelText(/^Your price/), '150')
    await userEvent.type(screen.getByLabelText(/^Quantity/), '20')
    await userEvent.type(screen.getByLabelText(/^Last day/), daysAfter(todayInSriLanka(), 7))
    await userEvent.click(screen.getByRole('checkbox'))
    answer = () => json(200, { ...beans, quantityAvailable: 15 })
    await click('Send offer')

    await waitFor(() => expect(fact('Available')).toHaveTextContent('15 Kilogram'))
    expect(screen.getByRole('alert')).toHaveTextContent(/^Your offer was not sent, because less/)
    expect(asked).toHaveLength(2)
  })

  it('says when the listing is not for sale any more', async () => {
    answer = () => json(404, { status: 404 })
    renderAt('/market/listings/7')

    expect(await screen.findByText('This listing is not for sale now')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Back to Market' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
  })

  it.each(['abc', '0', '-1', '1.5'])('asks nothing for the wrong address %s', async (id) => {
    renderAt(`/market/listings/${id}`)
    expect(await screen.findByText('This listing is not for sale now')).toBeInTheDocument()
    expect(asked).toEqual([])
  })

  it.each([401, 403])('asks to sign in when the server refuses (%i)', async (status) => {
    answer = () => json(status, { status })
    renderAt('/market/listings/7')
    expect(await screen.findByText('Sign in to see the market')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
  })

  it('says when loading failed, and can try again', async () => {
    answer = () => json(500, { status: 500 })
    renderAt('/market/listings/7')
    expect(await screen.findByText('The produce could not be loaded')).toBeInTheDocument()

    answer = () => json(200, beans)
    await click('Try again')
    expect(await title()).toBeInTheDocument()
  })

  it('says so when it is opened without internet, and loads when it is back', async () => {
    act(() => onlineManager.setOnline(false))
    answer = () => Promise.reject(new TypeError('Failed to fetch'))
    renderAt('/market/listings/7')
    expect(await screen.findByText('The produce could not be loaded')).toBeInTheDocument()

    answer = () => json(200, beans)
    act(() => onlineManager.setOnline(true))
    expect(await title()).toBeInTheDocument()
  })

  it('keeps the details and says that they may be old when a reload fails', async () => {
    renderAt('/market/listings/7')
    await title()
    answer = () => json(500, { status: 500 })
    reload()

    expect(await screen.findByRole('alert')).toHaveTextContent('These details may be old')
    expect(await title()).toBeInTheDocument()
  })

  it('takes the details away when a reload says that it is not for sale any more', async () => {
    renderAt('/market/listings/7')
    await title()
    answer = () => json(404, { status: 404 })
    reload()

    expect(await screen.findByText('This listing is not for sale now')).toBeInTheDocument()
    expect(screen.queryByText('Kandy')).not.toBeInTheDocument()
  })

  it('shows Sinhala names', async () => {
    await act(() => i18n.changeLanguage('si'))
    renderAt('/market/listings/7')
    expect(await screen.findByRole('heading', { level: 1, name: 'බෝංචි' })).toBeInTheDocument()
    expect(screen.getByText('1,250.5 කිලෝග්‍රෑම්')).toBeInTheDocument()
    expect(screen.getByText('මහනුවර')).toBeInTheDocument()
  })
})
