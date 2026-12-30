import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { accessibilityProblems } from '../../../test/axe'
import { dealerRoutes } from '..'
import type {
  ChangeOrderStatus,
  ReceivedOrder,
  ReceivedOrderDetails,
  ReceivedOrders,
} from '../api/receivedOrders'

// Made-up people, products and prices only (docs/rules/README.md)
const order: ReceivedOrder = {
  id: 7,
  kind: 'ORDER',
  status: 'NEW',
  totalLkr: 3000,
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
}
const enquiry: ReceivedOrder = {
  id: 8,
  kind: 'ENQUIRY',
  status: 'NEW',
  totalLkr: null,
  message: 'Test question',
  createdAt: '2026-12-28T04:30:00Z',
  items: [],
}

const json = (status: number, body: unknown) => Response.json(body, { status })

let list: ReceivedOrders
let details: ReceivedOrderDetails
let asked: string[]
let sent: ChangeOrderStatus[]
/** The answer to a change of the status */
let answer: () => Response
/** Set when reading fails */
let readStatus: number | undefined

beforeEach(() => {
  list = {
    items: [order, enquiry],
    totalItems: 2,
    totalPages: 1,
    counts: [
      { status: 'NEW', count: 2 },
      { status: 'CONFIRMED', count: 0 },
    ],
  }
  details = {
    order,
    farmer: {},
    nextStatuses: ['CONFIRMED', 'CANCELLED'],
  }
  asked = []
  sent = []
  readStatus = undefined
  answer = () => {
    const status = sent.at(-1)?.status
    details = { ...details, order: { ...details.order, status }, nextStatuses: [] }
    return json(200, details)
  }
  vi.stubGlobal('scrollTo', vi.fn())
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    const { pathname, search } = new URL(url, 'http://localhost')
    if (init?.method === 'POST') {
      sent.push(JSON.parse(String(init.body)) as ChangeOrderStatus)
      return answer()
    }
    asked.push(pathname + search)
    if (readStatus) return json(readStatus, { status: readStatus })
    return json(200, pathname.endsWith('/received') ? list : details)
  })
})

afterEach(() => vi.unstubAllGlobals())

function openAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(dealerRoutes, { initialEntries: [path] })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

const click = async (name: string | RegExp) =>
  userEvent.click(await screen.findByRole('button', { name }))

describe('Orders a dealer received (ATC-083)', () => {
  it('shows what farmers ordered and asked', async () => {
    openAt('/shop/orders')

    expect(await screen.findByRole('heading', { name: 'Order 7' })).toBeVisible()
    expect(screen.getByText('2 × 1 Piece · Rs 1,500 for one package')).toBeVisible()
    expect(screen.getByText('Rs 3,000')).toBeVisible()
    expect(screen.getByRole('heading', { name: 'Enquiry 8' })).toBeVisible()
    expect(screen.getByText('Test question')).toBeVisible()
    expect(screen.getByRole('link', { name: 'Open it: Order 7' })).toHaveAttribute(
      'href',
      '/shop/orders/7',
    )
  })

  it('keeps the chosen status in the page address', async () => {
    const router = openAt('/shop/orders?page=2')
    await click('Received · 2')

    await waitFor(() => expect(router.state.location.search).toBe('?status=NEW'))
    expect(asked).toEqual([
      '/api/inputshop/orders/received?page=1',
      '/api/inputshop/orders/received?page=0&status=NEW',
    ])
  })

  it('says that there are no orders yet', async () => {
    list = { items: [], totalItems: 0, totalPages: 0, counts: [] }
    openAt('/shop/orders')

    expect(await screen.findByText('No orders yet')).toBeVisible()
  })

  it('says when the orders cannot be loaded, and tries again', async () => {
    readStatus = 500
    openAt('/shop/orders')
    await screen.findByText('The orders could not be loaded')

    readStatus = undefined
    await click('Try again')

    expect(await screen.findByRole('heading', { name: 'Order 7' })).toBeVisible()
  })
})

describe('One received order (ATC-083)', () => {
  it('confirms the order the dealer sees, and says so', async () => {
    openAt('/shop/orders/7')
    await click('Confirm the order')

    const news = await screen.findByText('The new status is saved, and the farmer is told.')
    expect(sent).toEqual([{ seenStatus: 'NEW', status: 'CONFIRMED' }])
    expect(screen.getByText('Confirmed')).toBeVisible()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
    // The button is gone, so the focus is at the news and not at the top of the page
    expect(document.activeElement).toContainElement(news)
  })

  it('offers only the steps the server allows', async () => {
    details = { ...details, order: { ...order, status: 'READY' }, nextStatuses: ['COMPLETED'] }
    openAt('/shop/orders/7')

    expect(await screen.findByRole('button', { name: 'The farmer has it' })).toBeVisible()
    expect(screen.getAllByRole('button')).toHaveLength(1)
  })

  it('has no buttons for a closed order', async () => {
    details = { ...details, order: { ...order, status: 'COMPLETED' }, nextStatuses: [] }
    openAt('/shop/orders/7')

    expect(await screen.findByText(/This order is closed/)).toBeVisible()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  it('answers an enquiry', async () => {
    details = { ...details, order: enquiry, nextStatuses: ['COMPLETED', 'CANCELLED'] }
    openAt('/shop/orders/8')
    await click('I answered it')

    await screen.findByText(/This enquiry is closed/)
    expect(sent).toEqual([{ seenStatus: 'NEW', status: 'COMPLETED' }])
  })

  it('cancels only with a reason', async () => {
    openAt('/shop/orders/7')
    await click('Cancel it')
    await click('Cancel it now')
    expect(await screen.findByText('Write a reason.')).toBeVisible()
    expect(sent).toEqual([])

    await userEvent.type(screen.getByLabelText('Why do you cancel it?'), ' Sold out ')
    await click('Cancel it now')

    expect(await screen.findByText('Cancelled')).toBeVisible()
    expect(sent).toEqual([{ seenStatus: 'NEW', status: 'CANCELLED', reason: 'Sold out' }])
  })

  it('keeps what was typed when the server refuses the reason or cannot be reached', async () => {
    openAt('/shop/orders/7')
    await click('Cancel it')
    const reason = screen.getByLabelText('Why do you cancel it?')
    await userEvent.type(reason, 'Sold out')

    answer = () => json(400, { status: 400 })
    await click('Cancel it now')
    expect(await screen.findByText(/This reason was not accepted/)).toBeVisible()

    answer = () => json(500, { status: 500 })
    await click('Cancel it now')
    expect(await screen.findByText(/The status could not be saved/)).toBeVisible()
    expect(reason).toHaveValue('Sold out')
  })

  it('shows the order again when somebody else was faster', async () => {
    openAt('/shop/orders/7')
    await screen.findByRole('button', { name: 'Confirm the order' })
    answer = () => {
      details = { ...details, order: { ...order, status: 'CONFIRMED' }, nextStatuses: ['READY'] }
      return json(409, { status: 409, code: 'ORDER_CHANGED' })
    }
    await click('Confirm the order')

    expect(await screen.findByText(/Nothing was saved, because this order changed/)).toBeVisible()
    expect(await screen.findByRole('button', { name: 'It is ready' })).toBeEnabled()
  })

  it('shows only the contact details the farmer shares', async () => {
    details = { ...details, farmer: { ...details.farmer, phone: '+94110000000' } }
    openAt('/shop/orders/7')

    expect(await screen.findByRole('link', { name: '011 000 0000' })).toHaveAttribute(
      'href',
      'tel:+94110000000',
    )
    expect(screen.queryByText('Email address')).not.toBeInTheDocument()
  })

  it('says when the farmer shares nothing', async () => {
    openAt('/shop/orders/7')

    expect(await screen.findByText(/does not share contact details/)).toBeVisible()
  })

  it.each(['/shop/orders/7', '/shop/orders/x'])(
    'says when there is no such order: %s',
    async (path) => {
      readStatus = 404
      openAt(path)

      expect(await screen.findByText('This order was not found')).toBeVisible()
    },
  )

  it('has no accessibility mistakes, also with the open form', async () => {
    openAt('/shop/orders/7')
    await click('Cancel it')

    expect(await accessibilityProblems()).toEqual([])
  })
})
