import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore, type Role } from '../../../stores/session'
import type { MyOrders, Order } from '../api/queries'
import { marketplaceRoutes, orderRoutes } from '../routes'

// Made-up crops and prices only (docs/rules/README.md)
const selling: Order = {
  id: 5,
  listingId: 7,
  side: 'FARMER',
  crop: { nameEn: 'Test beans' },
  variety: { nameEn: 'Test green' },
  district: { nameEn: 'Test district' },
  quantity: 20.5,
  unit: { nameEn: 'Kilogram' },
  unitPrice: 150.5,
  totalAmount: 3085.25,
  collectionTerms: 'Test pickup in the morning',
  status: 'OFFER_ACCEPTED',
  createdAt: '2026-12-20T05:00:00Z',
  canSuggestDate: true,
  canConfirmDate: false,
}
const buying: Order = {
  ...selling,
  id: 6,
  side: 'BUYER',
  crop: { nameEn: 'Test onions' },
  status: 'AWAITING_CONFIRMATION',
  collectionDate: '2099-01-20',
  canSuggestDate: false,
  canConfirmDate: true,
}

const counts = (accepted: number, awaiting: number): MyOrders['counts'] => [
  { status: 'OFFER_ACCEPTED', count: accepted },
  { status: 'AWAITING_CONFIRMATION', count: awaiting },
  { status: 'READY_FOR_COLLECTION', count: 0 },
  { status: 'COMPLETED', count: 0 },
  { status: 'CANCELLED', count: 0 },
]

const page = (items: Order[], more: Partial<MyOrders> = {}): MyOrders => ({
  items,
  page: 0,
  size: 20,
  totalItems: items.length,
  totalPages: 1,
  counts: counts(1, 1),
  ...more,
})

let asked: string[]
let answer: (query: URLSearchParams) => { status: number; body: unknown }

beforeEach(() => {
  asked = []
  answer = () => ({ status: 200, body: page([buying, selling]) })
  vi.stubGlobal('scrollTo', vi.fn())
  vi.stubGlobal('fetch', (address: string) => {
    asked.push(String(address))
    const { status, body } = answer(new URL(String(address), 'http://test').searchParams)
    return Promise.resolve(new Response(JSON.stringify(body), { status }))
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  useSessionStore.getState().clear()
})

function showPage(address = '/market/orders') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(
    [{ path: 'market', children: [...marketplaceRoutes, ...orderRoutes] }],
    { initialEntries: [address] },
  )
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

const card = (crop: string) =>
  screen.getByRole('heading', { name: crop }).closest('li') as HTMLElement

describe('My orders (ATC-070)', () => {
  it('shows what I buy and what I sell, with the status and what comes next', async () => {
    showPage()

    await screen.findByRole('heading', { name: 'Test beans' })
    const beans = within(card('Test beans'))
    expect(beans.getByText('You sell')).toBeInTheDocument()
    expect(beans.getByText('Offer accepted')).toBeInTheDocument()
    expect(beans.getByText('20.5 Kilogram')).toBeInTheDocument()
    expect(beans.getByText('Rs 150.50')).toBeInTheDocument()
    expect(beans.getByText('Rs 3,085.25')).toBeInTheDocument()
    expect(beans.getByText('Test green · Test district')).toBeInTheDocument()
    // The notes can be long: they are on the page of the order
    expect(beans.queryByText('Test pickup in the morning')).not.toBeInTheDocument()
    expect(beans.getByText('Not agreed yet')).toBeInTheDocument()
    expect(beans.getByText('Suggest a collection date to the buyer.')).toBeInTheDocument()

    const onions = within(card('Test onions'))
    expect(onions.getByText('You buy')).toBeInTheDocument()
    expect(onions.getByText('Awaiting confirmation')).toBeInTheDocument()
    expect(onions.getByText('Suggested collection date')).toBeInTheDocument()
    expect(onions.getByText('Tue 20 Jan 2099')).toBeInTheDocument()
    expect(onions.getByRole('link', { name: 'See order: Test onions' })).toHaveAttribute(
      'href',
      '/market/orders/6',
    )
    expect(asked).toEqual(['/api/marketplace/orders?page=0'])
  })

  it('filters by status, and keeps the status in the page address', async () => {
    const router = showPage()
    await screen.findByRole('heading', { name: 'Test beans' })
    expect(screen.getByRole('button', { name: 'All · 2' })).toHaveAttribute('aria-pressed', 'true')

    answer = () => ({ status: 200, body: page([buying]) })
    await userEvent.click(screen.getByRole('button', { name: 'Awaiting confirmation · 1' }))

    await vi.waitFor(() =>
      expect(screen.queryByRole('heading', { name: 'Test beans' })).not.toBeInTheDocument(),
    )
    expect(await screen.findByRole('heading', { name: 'Test onions' })).toBeInTheDocument()
    expect(router.state.location.search).toBe('?status=AWAITING_CONFIRMATION')
    expect(asked.at(-1)).toBe('/api/marketplace/orders?page=0&status=AWAITING_CONFIRMATION')

    answer = () => ({ status: 200, body: page([], { totalPages: 0 }) })
    await userEvent.click(screen.getByRole('button', { name: 'Cancelled · 0' }))
    expect(await screen.findByText('You have no orders with this status')).toBeInTheDocument()
  })

  it('opens the page from the address and goes to the next one', async () => {
    answer = (query) => ({
      status: 200,
      body: page([query.get('page') === '1' ? selling : buying], { totalItems: 41, totalPages: 3 }),
    })
    const router = showPage('/market/orders?page=2')

    expect(await screen.findByText('Page 2 of 3')).toBeInTheDocument()
    expect(asked).toEqual(['/api/marketplace/orders?page=1'])
    await userEvent.click(screen.getByRole('button', { name: 'Next' }))

    expect(await screen.findByText('Page 3 of 3')).toBeInTheDocument()
    expect(router.state.location.search).toBe('?page=3')
  })

  it('ignores a status and a page in the address that do not exist', async () => {
    showPage('/market/orders?status=LOST&page=0')

    await screen.findByRole('heading', { name: 'Test beans' })
    expect(asked).toEqual(['/api/marketplace/orders?page=0'])
  })

  it('leads back to the first page when the page is empty', async () => {
    answer = (query) => ({
      status: 200,
      body: page(query.get('page') === '0' ? [selling] : [], { totalItems: 1 }),
    })
    showPage('/market/orders?page=9')

    await userEvent.click(await screen.findByRole('button', { name: 'Go to the first page' }))

    expect(await screen.findByRole('heading', { name: 'Test beans' })).toBeInTheDocument()
  })

  it('says what an order is when there are none', async () => {
    answer = () => ({ status: 200, body: page([], { totalPages: 0, counts: counts(0, 0) }) })
    showPage()

    expect(await screen.findByText('No orders yet')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^All/ })).not.toBeInTheDocument()
  })

  it.each([401, 403])('asks to sign in after a %i', async (status) => {
    answer = () => ({ status, body: { status } })
    showPage()

    expect(await screen.findByText('Sign in to see your orders')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
  })

  it('tries again after an error', async () => {
    answer = () => ({ status: 500, body: {} })
    showPage()

    const retry = await screen.findByRole('button', { name: 'Try again' })
    expect(screen.getByText('Your orders could not be loaded')).toBeInTheDocument()
    answer = () => ({ status: 200, body: page([selling]) })
    await userEvent.click(retry)

    expect(await screen.findByRole('heading', { name: 'Test beans' })).toBeInTheDocument()
  })

  it('is linked from the Market page, only for farmers and buyers', async () => {
    answer = () => ({ status: 500, body: {} })
    showPage('/market')
    await screen.findByRole('heading', { level: 1 })
    const link = () => screen.queryByRole('link', { name: 'See my orders' })
    const signInAs = (role: Role) =>
      act(() => useSessionStore.getState().signIn('token-1', { id: 1, roles: [role] }))

    signInAs('ADMIN')
    expect(link()).not.toBeInTheDocument()
    signInAs('BUYER')
    expect(link()).toHaveAttribute('href', '/market/orders')
    signInAs('FARMER')
    expect(link()).toHaveAttribute('href', '/market/orders')
  })
})
