import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { daysAfter, todayInSriLanka } from '../../../lib/format'
import { listingKeys, type Order, type OrderDetails } from '../api/queries'
import { marketplaceRoutes, orderRoutes } from '../routes'

const REASON = 'The rain damaged the crop.'

// Made-up crops and prices only (docs/rules/README.md)
const order: Order = {
  id: 5,
  listingId: 7,
  side: 'FARMER',
  crop: { nameEn: 'Test beans' },
  district: { nameEn: 'Test district' },
  quantity: 40,
  unit: { nameEn: 'Kilogram' },
  unitKind: 'WEIGHT',
  unitPrice: 150.5,
  totalAmount: 6020,
  collectionDate: '2099-01-20',
  status: 'READY_FOR_COLLECTION',
  createdAt: '2026-12-20T05:00:00Z',
  canSuggestQuantity: true,
  canCancel: true,
}
const details = (change: Partial<Order>): OrderDetails => ({
  order: { ...order, ...change },
  history: [],
})
const completed = details({
  status: 'COMPLETED',
  finalQuantity: 40,
  completedAt: '2099-01-20T05:00:00Z',
  canSuggestQuantity: false,
  canCancel: false,
})
const cancelled: OrderDetails = {
  order: { ...order, status: 'CANCELLED', canSuggestQuantity: false, canCancel: false },
  history: [
    {
      status: 'CANCELLED',
      changedBy: 'FARMER',
      changedAt: '2026-12-25T05:00:00Z',
      note: REASON,
    },
  ],
}

type Answer = { status: number; body: unknown }

/** What the server has now */
let current: Answer
let sent: { method: string; path: string; body: unknown }[]
let save: () => Answer | Promise<Answer>

const ok = (body: OrderDetails): Answer => ({ status: 200, body })
const refuse = (status: number, code: string) => ({ status, body: { status, code } })
/** The server saves the step, and has the new order from now on */
const saves = (body: OrderDetails) => () => (current = ok(body))

beforeEach(() => {
  current = ok(details({}))
  sent = []
  save = () => ({ status: 500, body: {} })
  vi.stubGlobal('scrollTo', vi.fn())
  vi.stubGlobal('fetch', async (address: string, init?: RequestInit) => {
    let answer = current
    if (init?.method && init.method !== 'GET') {
      const body: unknown = JSON.parse(String(init.body))
      sent.push({ method: init.method, path: String(address), body })
      answer = await save()
    }
    return new Response(JSON.stringify(answer.body), { status: answer.status })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function showPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(
    [{ path: 'market', children: [...marketplaceRoutes, ...orderRoutes] }],
    { initialEntries: ['/market/orders/5'] },
  )
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return client
}

const label = 'Why do you cancel?'
const open = 'Cancel this order'
const send = 'Cancel the order now'
const keep = 'Keep the order'
const click = async (name: string) => userEvent.click(await screen.findByRole('button', { name }))

async function giveReason(reason: string) {
  await click(open)
  await userEvent.click(screen.getByLabelText(label))
  await userEvent.paste(reason)
}

describe('Cancel an order (ATC-074)', () => {
  it('asks for a reason first, and says what happens', async () => {
    showPage()
    await click(open)

    expect(screen.getByLabelText(label)).toHaveFocus()
    expect(screen.getByText(/This cannot be undone/)).toBeInTheDocument()
    expect(screen.getByText(/The other side can read it/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: open })).not.toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it.each(['FARMER', 'BUYER'] as const)('lets the %s cancel with a reason', async (side) => {
    current = ok(details({ side }))
    showPage()
    save = saves(cancelled)
    await giveReason(`  ${REASON} `)
    await click(send)

    const news = await screen.findByText('You cancelled this order.')
    expect(news.closest('[tabindex="-1"]')).toHaveFocus()
    expect(sent).toEqual([
      { method: 'POST', path: '/api/marketplace/orders/5/cancel', body: { reason: REASON } },
    ])
    expect(screen.getByText('This order was cancelled.')).toBeInTheDocument()
    expect(screen.getByText(REASON)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: open })).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Final quantity' })).not.toBeInTheDocument()
  })

  it.each([
    ['', 'Enter a reason.'],
    ['   ', 'Enter a reason.'],
    ['x'.repeat(501), 'Keep the reason to 500 characters or fewer.'],
  ])('does not send a missing or long reason (%#)', async (reason, message) => {
    showPage()
    await giveReason(reason)
    await click(send)

    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(screen.getByLabelText(label)).toHaveAttribute('aria-invalid', 'true')
    expect(sent).toEqual([])
  })

  it('keeps the order when I change my mind', async () => {
    showPage()
    await giveReason(REASON)
    await click(keep)

    expect(screen.getByRole('button', { name: open })).toHaveFocus()
    expect(screen.queryByLabelText(label)).not.toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it('is not there when the server does not allow it', async () => {
    current = ok(completed)
    showPage()

    expect(await screen.findByText('This sale is completed.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: open })).not.toBeInTheDocument()
  })

  it('says that nothing was saved when the other side was faster', async () => {
    showPage()
    save = () => {
      current = ok(completed)
      return refuse(409, 'ORDER_CHANGED')
    }
    await giveReason(REASON)
    await click(send)

    expect(await screen.findByText(/this order was changed in the meantime/)).toBeInTheDocument()
    expect(await screen.findByText('This sale is completed.')).toBeInTheDocument()
    expect(screen.queryByLabelText(label)).not.toBeInTheDocument()
    expect(screen.queryByText('You cancelled this order.')).not.toBeInTheDocument()
  })

  it('keeps the reason when saving fails', async () => {
    showPage()
    await giveReason(REASON)
    await click(send)

    expect(await screen.findByText(/The order could not be cancelled/)).toBeInTheDocument()
    expect(screen.getByLabelText(label)).toHaveValue(REASON)
  })

  it('marks a reason that only the server refused', async () => {
    showPage()
    save = () => refuse(400, 'VALIDATION_FAILED')
    await giveReason(REASON)
    await click(send)

    expect(await screen.findByText(/The server did not accept this/)).toBeInTheDocument()
    expect(screen.queryByText(/could not be cancelled/)).not.toBeInTheDocument()
  })

  it('cannot be sent twice', async () => {
    showPage()
    let finish: (answer: Answer) => void = () => undefined
    save = () => new Promise<Answer>((resolve) => (finish = resolve))
    await giveReason(REASON)
    await click(send)

    expect(await screen.findByRole('button', { name: 'Saving…' })).toBeDisabled()
    expect(screen.getByRole('button', { name: keep })).toBeDisabled()
    finish(saves(cancelled)())
    expect(await screen.findByText('You cancelled this order.')).toBeInTheDocument()
    expect(sent).toHaveLength(1)
  })

  it('removes an older message that is not true any more', async () => {
    showPage()
    save = saves(details({ finalQuantity: 40, finalTotal: 6020, finalQuantityBy: 'FARMER' }))
    await click('Send this quantity')
    expect(await screen.findByText(/The final quantity was saved/)).toBeInTheDocument()
    save = saves(cancelled)
    await giveReason(REASON)
    await click(send)

    expect(await screen.findByText('You cancelled this order.')).toBeInTheDocument()
    expect(screen.queryByText(/The final quantity was saved/)).not.toBeInTheDocument()
  })

  it('removes the message about a date too', async () => {
    current = ok(details({ status: 'OFFER_ACCEPTED', collectionDate: null, canSuggestDate: true }))
    showPage()
    save = saves(details({ status: 'AWAITING_CONFIRMATION', canSuggestDate: true }))
    await userEvent.type(
      await screen.findByLabelText('Collection date'),
      daysAfter(todayInSriLanka(), 3),
    )
    await click('Send this date')
    expect(await screen.findByText(/Your date was saved/)).toBeInTheDocument()
    save = saves(cancelled)
    await giveReason(REASON)
    await click(send)

    expect(await screen.findByText('You cancelled this order.')).toBeInTheDocument()
    expect(screen.queryByText(/Your date was saved/)).not.toBeInTheDocument()
  })

  it('loads the listings again, because the quantity went back', async () => {
    const client = showPage()
    client.setQueryData(listingKeys.all, [])
    save = saves(cancelled)
    await giveReason(REASON)
    await click(send)

    await waitFor(() => expect(client.getQueryState(listingKeys.all)?.isInvalidated).toBe(true))
  })
})
