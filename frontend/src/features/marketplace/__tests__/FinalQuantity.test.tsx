import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Order, OrderDetails } from '../api/queries'
import { marketplaceRoutes, orderRoutes } from '../routes'

type Side = 'FARMER' | 'BUYER'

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
  canComplete: false,
}
const details = (change: Partial<Order>): OrderDetails => ({
  order: { ...order, ...change },
  history: [],
})

/** One side entered 38.5 kg, and the other one has to confirm */
const suggested = (side: Side, by: Side, finalQuantity = 38.5) =>
  details({
    side,
    finalQuantity,
    finalTotal: finalQuantity * 150.5,
    finalQuantityBy: by,
    canComplete: side !== by,
  })
const completed = (side: Side) =>
  details({
    side,
    status: 'COMPLETED',
    finalQuantity: 38.5,
    finalTotal: 5794.25,
    totalAmount: 5794.25,
    finalQuantityBy: 'FARMER',
    completedAt: '2099-01-20T05:00:00Z',
    canSuggestQuantity: false,
  })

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
}

const label = 'Final quantity (Kilogram)'
const send = 'Send this quantity'
const confirm = 'Confirm and complete'
const change = 'Change the quantity'
const another = 'Enter another quantity'
const click = async (name: string) => userEvent.click(await screen.findByRole('button', { name }))

async function enter(quantity: string) {
  const field = await screen.findByLabelText(label)
  await userEvent.clear(field)
  if (quantity) await userEvent.type(field, quantity)
}

const card = async () =>
  within((await screen.findByRole('heading', { name: 'Final quantity' })).closest('section')!)

describe('Final quantity (ATC-071)', () => {
  it('starts with the agreed quantity, and shows the total while I type', async () => {
    showPage()

    expect(await screen.findByLabelText(label)).toHaveValue('40')
    const final = await card()
    expect(final.getByText('Rs 6,020')).toBeInTheDocument()
    expect(
      final.getByText('You agreed on 40 Kilogram. Enter the same or less.'),
    ).toBeInTheDocument()
    await enter('38.5')
    expect(final.getByText('Rs 5,794.25')).toBeInTheDocument()
    await enter('')
    expect(final.getByText('Enter the quantity to see the total.')).toBeInTheDocument()
  })

  it.each<[Side, string]>([
    ['FARMER', 'The buyer has to confirm the final quantity that you entered.'],
    ['BUYER', 'The farmer has to confirm the final quantity that you entered.'],
  ])('lets the %s send it, and then waits for the other side', async (side, next) => {
    current = ok(details({ side }))
    showPage()
    save = saves(suggested(side, side))
    await enter('38.5')
    await click(send)

    const news = await screen.findByText(/The final quantity was saved/)
    expect(news.closest('[tabindex="-1"]')).toHaveFocus()
    expect(sent).toEqual([
      {
        method: 'PUT',
        path: '/api/marketplace/orders/5/final-quantity',
        body: { finalQuantity: 38.5 },
      },
    ])
    expect(screen.getByText(next)).toBeInTheDocument()
    expect((await card()).getByText('38.5 Kilogram')).toBeInTheDocument()
    expect(screen.queryByLabelText(label)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: confirm })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: change })).toBeInTheDocument()
  })

  it.each([
    ['', 'Enter the quantity.'],
    ['0', 'Enter a number above 0, with up to 3 decimals.'],
    ['abc', 'Enter a number above 0, with up to 3 decimals.'],
    ['1.2345', 'Enter a number above 0, with up to 3 decimals.'],
    ['40.5', 'This is more than you agreed. Enter 40 Kilogram or less.'],
  ])('does not send the quantity "%s"', async (quantity, message) => {
    showPage()
    await enter(quantity)
    await click(send)

    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(screen.getByLabelText(label)).toHaveAttribute('aria-invalid', 'true')
    expect(sent).toEqual([])
  })

  it('takes only whole numbers of pieces', async () => {
    current = ok(details({ unitKind: 'COUNT' }))
    showPage()
    await enter('38.5')
    await click(send)

    expect(await screen.findByText(/Pieces must be a whole number/)).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it('shows the other side both quantities and the final total before they confirm', async () => {
    current = ok(suggested('BUYER', 'FARMER'))
    showPage()

    const final = await card()
    expect(final.getByText('40 Kilogram')).toBeInTheDocument()
    expect(final.getByText('38.5 Kilogram')).toBeInTheDocument()
    expect(final.getByText('Rs 5,794.25')).toBeInTheDocument()
    expect(final.getByText(/the order is completed and cannot be changed/)).toBeInTheDocument()
    expect(
      screen.getByText('The farmer entered the final quantity. Confirm it, or enter another one.'),
    ).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it('completes the order with the quantity on the screen', async () => {
    current = ok(suggested('BUYER', 'FARMER'))
    showPage()
    save = saves(completed('BUYER'))
    await click(confirm)

    const news = await screen.findByText(/The sale is completed/)
    expect(news.closest('[tabindex="-1"]')).toHaveFocus()
    expect(sent).toEqual([
      {
        method: 'POST',
        path: '/api/marketplace/orders/5/complete',
        body: { finalQuantity: 38.5 },
      },
    ])
    expect(screen.getByText('Completed')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Final quantity' })).not.toBeInTheDocument()
  })

  it('shows what was really sold on a completed order', async () => {
    current = ok(completed('FARMER'))
    showPage()

    const value = async (name: string) => (await screen.findByText(name)).nextElementSibling
    expect(await value('Final quantity')).toHaveTextContent('38.5 Kilogram')
    expect(await value('Agreed quantity')).toHaveTextContent('40 Kilogram')
    expect(await value('Final total')).toHaveTextContent('Rs 5,794.25')
    expect(await value('Completed on')).toHaveTextContent('20 Jan 2099')
    expect(screen.queryByRole('button', { name: confirm })).not.toBeInTheDocument()
  })

  it('lets the other side answer with another quantity', async () => {
    current = ok(suggested('BUYER', 'FARMER'))
    showPage()
    await click(another)
    expect(await screen.findByLabelText(label)).toHaveFocus()
    save = saves(suggested('BUYER', 'BUYER', 36))
    await enter('36')
    await click(send)

    expect(await screen.findByText(/The final quantity was saved/)).toBeInTheDocument()
    expect(sent.map(({ body }) => body)).toEqual([{ finalQuantity: 36 }])
    expect(screen.queryByRole('button', { name: confirm })).not.toBeInTheDocument()
  })

  it('asks to confirm when I enter the same quantity as the other side', async () => {
    current = ok(suggested('BUYER', 'FARMER'))
    showPage()
    await click(another)
    save = saves(suggested('BUYER', 'FARMER'))
    await click(send)

    expect(await screen.findByText(/The other side already entered this quantity/)).toBeVisible()
    expect(screen.queryByText(/The final quantity was saved/)).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: confirm })).toBeInTheDocument()
  })

  it('goes back without saving', async () => {
    current = ok(suggested('FARMER', 'FARMER'))
    showPage()
    await click(change)
    await enter('30')
    await click('Cancel')

    expect(screen.getByRole('button', { name: change })).toHaveFocus()
    expect(screen.queryByLabelText(label)).not.toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it('shows the new quantity when it was changed before I confirmed', async () => {
    current = ok(suggested('BUYER', 'FARMER'))
    showPage()
    save = () => {
      current = ok(suggested('BUYER', 'FARMER', 37))
      return refuse(409, 'ORDER_CHANGED')
    }
    await click(confirm)

    expect(await screen.findByText(/this order was changed in the meantime/)).toBeInTheDocument()
    expect(await screen.findByText('37 Kilogram')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: confirm })).toBeEnabled()
  })

  it('keeps what I typed when saving fails', async () => {
    showPage()
    await enter('38')
    await click(send)

    expect(await screen.findByText(/The final quantity could not be saved/)).toBeInTheDocument()
    expect(screen.getByLabelText(label)).toHaveValue('38')
  })

  it('marks a quantity that only the server refused', async () => {
    showPage()
    save = () => refuse(400, 'VALIDATION_FAILED')
    await enter('38')
    await click(send)

    expect(await screen.findByText(/The server did not accept this/)).toBeInTheDocument()
    expect(screen.getByLabelText(label)).toHaveAttribute('aria-invalid', 'true')
    expect(screen.queryByText(/could not be saved/)).not.toBeInTheDocument()
  })

  it('cannot be confirmed twice', async () => {
    current = ok(suggested('BUYER', 'FARMER'))
    showPage()
    let finish: (answer: Answer) => void = () => undefined
    save = () => new Promise<Answer>((resolve) => (finish = resolve))
    await click(confirm)

    expect(await screen.findByRole('button', { name: 'Saving…' })).toBeDisabled()
    expect(screen.getByRole('button', { name: another })).toBeDisabled()
    finish(saves(completed('BUYER'))())
    expect(await screen.findByText(/The sale is completed/)).toBeInTheDocument()
    expect(sent).toHaveLength(1)
  })
})
