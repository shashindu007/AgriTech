import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore, type Role } from '../../../stores/session'
import { accessibilityProblems } from '../../../test/axe'
import { supplyOrderRoutes, supplyRoutes } from '..'
import type { PlacedOrder, PlacedOrders, PlaceOrder } from '../api/placedOrders'
import type { SupplyDetails } from '../api/supplies'

// Made-up people, products and prices only (docs/rules/README.md)
const placed: PlacedOrder = {
  order: {
    id: 7,
    kind: 'ORDER',
    status: 'NEW',
    totalLkr: 3000,
    collection: 'DELIVERY',
    message: 'Test message',
    createdAt: '2026-12-29T04:30:00Z',
    items: [
      {
        productId: 1,
        name: 'Test Spade',
        packageSize: 1,
        packageUnit: { nameEn: 'Piece' },
        quantity: 2,
        unitPriceLkr: 1500,
      },
    ],
  },
  dealer: { id: 5, businessName: 'Test Agro', hasShop: true },
}
const enquiry: PlacedOrder = {
  order: {
    ...placed.order,
    id: 8,
    kind: 'ENQUIRY',
    totalLkr: null,
    collection: null,
    message: 'Test question',
  },
  dealer: placed.dealer,
}

const json = (status: number, body: unknown) => Response.json(body, { status })

let details: SupplyDetails
let list: PlacedOrders
let one: PlacedOrder
let asked: string[]
let sent: PlaceOrder[]
/** The answer to a new order */
let answer: () => Response
/** Set when reading the orders fails */
let readStatus: number | undefined

beforeEach(() => {
  details = {
    product: {
      id: 1,
      name: 'Test Spade',
      packageSize: 1,
      packageUnit: { nameEn: 'Piece' },
      priceLkr: 1500,
      stockStatus: 'IN_STOCK',
      dealer: { id: 5, businessName: 'Test Agro', district: { nameEn: 'Kandy' } },
    },
    photoUrls: [],
  }
  list = { items: [placed, enquiry], page: 0, totalItems: 2, totalPages: 1 }
  one = placed
  asked = []
  sent = []
  readStatus = undefined
  answer = () => json(201, one)
  signIn('FARMER')
  vi.stubGlobal('scrollTo', vi.fn())
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    const { pathname, search } = new URL(url, 'http://localhost')
    if (init?.method === 'POST') {
      sent.push(JSON.parse(String(init.body)) as PlaceOrder)
      return answer()
    }
    asked.push(pathname + search)
    if (pathname.startsWith('/api/inputshop/products/')) return json(200, details)
    if (readStatus) return json(readStatus, { status: readStatus })
    return json(200, pathname.endsWith('/mine') ? list : one)
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  useSessionStore.getState().clear()
})

function signIn(role: Role) {
  useSessionStore.getState().signIn('token-1', { id: 1, fullName: 'Test Person', roles: [role] })
}

function openAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([...supplyRoutes, ...supplyOrderRoutes], {
    initialEntries: [path],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

const click = async (name: string) => userEvent.click(await screen.findByRole('button', { name }))

describe('Ordering farm supplies (ATC-082)', () => {
  it('sends the quantity, the price on the screen, the collection and a message', async () => {
    const router = openAt('/supplies/1')
    await click('Order it')
    const quantity = screen.getByLabelText('How many packages?')
    await userEvent.clear(quantity)
    await userEvent.type(quantity, '2')
    expect(screen.getByText('Total: Rs 3,000')).toBeVisible()
    await userEvent.selectOptions(
      screen.getByLabelText('How would you like to get it?'),
      'Please deliver it, if possible',
    )
    await userEvent.type(screen.getByLabelText(/Message to the dealer/), ' Test message ')
    await click('Send the order')

    expect(await screen.findByText('Your order is sent, and the dealer is told.')).toBeVisible()
    expect(router.state.location.pathname).toBe('/supplies/orders/7')
    expect(sent).toEqual([
      {
        kind: 'ORDER',
        productId: 1,
        quantity: 2,
        seenPriceLkr: 1500,
        collection: 'DELIVERY',
        message: 'Test message',
      },
    ])
  })

  it('sends a question without a quantity', async () => {
    one = enquiry
    openAt('/supplies/1')
    await click('Ask the dealer')
    await click('Send the question')
    expect(await screen.findByText('Write your question.')).toBeVisible()
    expect(sent).toEqual([])

    await userEvent.type(screen.getByLabelText('Your question'), 'Test question')
    await click('Send the question')

    expect(await screen.findByText(/Your question is sent/)).toBeVisible()
    expect(sent).toEqual([{ kind: 'ENQUIRY', productId: 1, message: 'Test question' }])
  })

  it.each(['0', '1.5', '-1', '1000001', 'x'])('refuses %s packages', async (typed) => {
    openAt('/supplies/1')
    await click('Order it')
    const quantity = screen.getByLabelText('How many packages?')
    await userEvent.clear(quantity)
    await userEvent.type(quantity, typed)
    await click('Send the order')

    expect(await screen.findByText('Enter a whole number of packages, 1 or more.')).toBeVisible()
    expect(screen.queryByText(/^Total/)).not.toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it('offers only a question for what is out of stock', async () => {
    details = { ...details, product: { ...details.product, stockStatus: 'OUT' } }
    openAt('/supplies/1')

    expect(await screen.findByRole('button', { name: 'Ask the dealer' })).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Order it' })).not.toBeInTheDocument()
  })

  it('offers nothing to an administrator', async () => {
    signIn('ADMIN')
    openAt('/supplies/1')

    expect(await screen.findByText('Before you buy or use it')).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Ask the dealer' })).not.toBeInTheDocument()
  })

  it('shows the new price when the dealer changed it, and keeps the form', async () => {
    openAt('/supplies/1')
    await click('Order it')
    details = { ...details, product: { ...details.product, priceLkr: 1600 } }
    answer = () => json(409, { status: 409, code: 'PRICE_CHANGED' })
    await click('Send the order')

    expect(await screen.findByText(/The dealer changed the price/)).toBeVisible()
    expect(await screen.findByText('Total: Rs 1,600')).toBeVisible()

    answer = () => json(201, one)
    await click('Send the order')
    await screen.findByText(/Your order is sent/)
    expect(sent.map((order) => order.seenPriceLkr)).toEqual([1500, 1600])
  })

  it.each([
    [409, 'CONFLICT', /does not have this many packages/],
    [409, 'OWN_LISTING', /This is your own product/],
    [400, undefined, /This was not accepted/],
    [403, undefined, /Only farmers can order here/],
    [500, undefined, /It was not sent/],
  ])('says why nothing was sent: %s %s', async (status, code, text) => {
    answer = () => json(status, { status, code })
    openAt('/supplies/1')
    await click('Order it')
    await click('Send the order')

    expect(await screen.findByText(text)).toBeVisible()
    expect(screen.getByLabelText('How many packages?')).toHaveValue('1')
  })

  it('has no accessibility mistakes in the form', async () => {
    openAt('/supplies/1')
    await click('Order it')
    expect(await accessibilityProblems()).toEqual([])
  })
})

describe('The orders a farmer sent (ATC-082)', () => {
  it('shows every order and question with its dealer', async () => {
    openAt('/supplies/orders')

    expect(await screen.findByRole('heading', { name: 'Order 7' })).toBeVisible()
    expect(screen.getByText('2 × 1 Piece · Rs 1,500 for one package')).toBeVisible()
    expect(screen.getByText('Delivery, if possible')).toBeVisible()
    expect(screen.getByRole('heading', { name: 'Enquiry 8' })).toBeVisible()
    // Nobody asks about a number of packages
    expect(screen.getByText('1 Piece · Rs 1,500 for one package')).toBeVisible()
    expect(screen.getAllByText('To Test Agro')).toHaveLength(2)
    expect(screen.getAllByText('Sent')).toHaveLength(2)
    expect(screen.getByRole('link', { name: 'Open it: Order 7' })).toHaveAttribute(
      'href',
      '/supplies/orders/7',
    )
    expect(await accessibilityProblems()).toEqual([])
  })

  it('says that there are no orders yet', async () => {
    list = { items: [], page: 0, totalItems: 0, totalPages: 0 }
    openAt('/supplies/orders')
    expect(await screen.findByText('You have no orders yet')).toBeVisible()
  })

  it('opens the first page from an old link', async () => {
    list = { items: [], page: 4, totalItems: 2, totalPages: 1 }
    openAt('/supplies/orders?page=5')
    await screen.findByText('There is nothing on this page')
    list = { items: [placed], page: 0, totalItems: 1, totalPages: 1 }
    await click('Go to the first page')

    expect(await screen.findByRole('heading', { name: 'Order 7' })).toBeVisible()
    expect(asked).toEqual([
      '/api/inputshop/orders/mine?page=4',
      '/api/inputshop/orders/mine?page=0',
    ])
  })

  it.each(['/supplies/orders', '/supplies/orders/7'])(
    'can load again after an error: %s',
    async (path) => {
      readStatus = 500
      openAt(path)
      await screen.findByText('Your orders could not be loaded')

      readStatus = undefined
      await click('Try again')
      expect(await screen.findByRole('heading', { name: 'Order 7' })).toBeVisible()
    },
  )

  it('shows the status and leads to the shop', async () => {
    one = { ...placed, order: { ...placed.order, status: 'CONFIRMED' } }
    openAt('/supplies/orders/7')

    expect(await screen.findByText('Confirmed')).toBeVisible()
    expect(screen.getByText('Your message')).toBeVisible()
    expect(screen.getByRole('link', { name: 'See the shop' })).toHaveAttribute('href', '/shops/5')
    expect(screen.queryByText(/Your order is sent/)).not.toBeInTheDocument()
  })

  it('shows the order also when the dealer is gone', async () => {
    one = { ...placed, dealer: { id: 5, businessName: null, hasShop: false } }
    openAt('/supplies/orders/7')

    expect(await screen.findByText('This dealer does not sell here any more.')).toBeVisible()
    expect(screen.queryByRole('link', { name: 'See the shop' })).not.toBeInTheDocument()
  })

  it.each(['/supplies/orders/7', '/supplies/orders/x'])(
    'says when there is no such order: %s',
    async (path) => {
      readStatus = 404
      openAt(path)
      expect(await screen.findByText('This order was not found')).toBeVisible()
    },
  )

  it('is opened from farm supplies, only by farmers', async () => {
    vi.stubGlobal('fetch', async () => json(200, { items: [], totalItems: 0, totalPages: 0 }))
    openAt('/supplies')
    await waitFor(() =>
      expect(screen.getByRole('link', { name: 'My orders and questions' })).toHaveAttribute(
        'href',
        '/supplies/orders',
      ),
    )
  })
})
