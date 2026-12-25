import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import i18n from '../../../i18n'
import { daysAfter, todayInSriLanka } from '../../../lib/format'
import { orderKeys, type Order, type OrderDetails } from '../api/queries'
import { marketplaceRoutes, orderRoutes } from '../routes'

// Made-up crops and prices only (docs/rules/README.md)
const order: Order = {
  id: 5,
  listingId: 7,
  side: 'FARMER',
  crop: { nameEn: 'Test beans' },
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
const accepted: OrderDetails = {
  order,
  history: [{ status: 'OFFER_ACCEPTED', changedBy: 'FARMER', changedAt: '2026-12-20T05:00:00Z' }],
}
const today = todayInSriLanka()
const day = '2099-01-20'

const awaiting = (side: 'FARMER' | 'BUYER', collectionDate = day): OrderDetails => ({
  order: {
    ...order,
    side,
    status: 'AWAITING_CONFIRMATION',
    collectionDate,
    canSuggestDate: side === 'FARMER',
    canConfirmDate: side === 'BUYER',
  },
  history: [
    ...(accepted.history ?? []),
    { status: 'AWAITING_CONFIRMATION', changedBy: 'FARMER', changedAt: '2026-12-21T05:00:00Z' },
  ],
})
const ready = (side: 'FARMER' | 'BUYER'): OrderDetails => ({
  order: {
    ...awaiting(side).order,
    status: 'READY_FOR_COLLECTION',
    canSuggestDate: false,
    canConfirmDate: false,
  },
  history: [
    ...(awaiting(side).history ?? []),
    { status: 'READY_FOR_COLLECTION', changedBy: 'BUYER', changedAt: '2026-12-22T05:00:00Z' },
  ],
})

type Answer = { status: number; body: unknown }

/** What the server has now */
let current: Answer
let sent: { method: string; path: string; body: unknown }[]
let save: () => Answer | Promise<Answer>
/** How often the order was loaded */
let loads: number

const refuse = (status: number, code: string, field?: string) => ({
  status,
  body: { status, code, ...(field && { errors: [{ field, message: 'No' }] }) },
})
/** The server saves the step, and has the new order from now on */
const saves = (details: OrderDetails) => () => (current = { status: 200, body: details })

beforeEach(() => {
  current = { status: 200, body: accepted }
  sent = []
  loads = 0
  save = () => ({ status: 500, body: {} })
  vi.stubGlobal('scrollTo', vi.fn())
  vi.stubGlobal('fetch', async (address: string, init?: RequestInit) => {
    let answer = current
    if (init?.method && init.method !== 'GET') {
      const body: unknown = JSON.parse(String(init.body))
      sent.push({ method: init.method, path: String(address), body })
      answer = await save()
    } else loads++
    return new Response(JSON.stringify(answer.body), { status: answer.status })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function showPage(id = '5') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(
    [{ path: 'market', children: [...marketplaceRoutes, ...orderRoutes] }],
    { initialEntries: [`/market/orders/${id}`] },
  )
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return client
}

const click = (name: string) => userEvent.click(screen.getByRole('button', { name }))
const dateField = () => screen.findByLabelText('Collection date')
/** A date field takes the whole date at once */
async function chooseDate(date: string) {
  const field = await dateField()
  await userEvent.clear(field)
  if (date) await userEvent.type(field, date)
}
const send = 'Send this date'
const confirm = 'Confirm this date'

describe('One order (ATC-070)', () => {
  it('shows the terms and every step with who took it', async () => {
    current = { status: 200, body: ready('BUYER') }
    showPage()

    expect(await screen.findByRole('heading', { level: 1, name: 'Test beans' })).toBeInTheDocument()
    expect(screen.getByText('You buy')).toBeInTheDocument()
    expect(screen.getByText('Rs 150.50')).toBeInTheDocument()
    expect(screen.getByText('Rs 3,085.25')).toBeInTheDocument()
    expect(screen.getByText('Test pickup in the morning')).toBeInTheDocument()
    expect(screen.getByText('Agreed collection date')).toBeInTheDocument()
    expect(screen.getByText('Tue 20 Jan 2099')).toBeInTheDocument()

    const steps = within(screen.getByRole('list', { name: 'What happened' })).getAllByRole(
      'listitem',
    )
    expect(steps).toHaveLength(3)
    expect(steps[0]).toHaveTextContent('Offer accepted')
    expect(steps[0]).toHaveTextContent('The farmer')
    expect(steps[2]).toHaveTextContent('Ready for collection')
    expect(steps[2]).toHaveTextContent('You')
    expect(steps[2]).toHaveTextContent('10:30 am')
    expect(screen.queryByRole('button', { name: confirm })).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Collection date')).not.toBeInTheDocument()
  })

  it('lets the farmer suggest a date', async () => {
    showPage()
    save = saves(awaiting('FARMER'))
    await chooseDate(daysAfter(today, 3))
    await click(send)

    const news = await screen.findByText(/Your date was saved/)
    expect(news.closest('[tabindex="-1"]')).toHaveFocus()
    expect(sent).toEqual([
      {
        method: 'PUT',
        path: '/api/marketplace/orders/5/collection-date',
        body: { collectionDate: daysAfter(today, 3) },
      },
    ])
    expect(screen.getAllByText('Awaiting confirmation')).not.toHaveLength(0)
    expect(screen.queryByLabelText('Collection date')).not.toBeInTheDocument()
  })

  it.each([
    ['', 'Choose the collection date.'],
    [daysAfter(today, -1), 'Choose a day from today to 365 days from now.'],
    [daysAfter(today, 366), 'Choose a day from today to 365 days from now.'],
  ])('does not send the date "%s"', async (date, message) => {
    showPage()
    await chooseDate(date)
    await click(send)

    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(await dateField()).toHaveAttribute('aria-invalid', 'true')
    expect(sent).toEqual([])
  })

  it('lets the farmer change the date until the buyer confirms', async () => {
    current = { status: 200, body: awaiting('FARMER') }
    showPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Change the date' }))
    expect(await dateField()).toHaveValue(day)

    await click('Cancel')
    expect(screen.queryByLabelText('Collection date')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Change the date' })).toHaveFocus()
    expect(sent).toEqual([])
  })

  it('lets the buyer confirm the date on the screen', async () => {
    current = { status: 200, body: awaiting('BUYER') }
    showPage()
    await screen.findByRole('button', { name: confirm })
    save = saves(ready('BUYER'))
    await click(confirm)

    const news = await screen.findByText(/You confirmed the collection date/)
    expect(news.closest('[tabindex="-1"]')).toHaveFocus()
    expect(sent).toEqual([
      {
        method: 'POST',
        path: '/api/marketplace/orders/5/confirm-date',
        body: { collectionDate: day },
      },
    ])
    expect(screen.queryByRole('button', { name: confirm })).not.toBeInTheDocument()
  })

  it('shows the new date when the farmer changed it before the buyer confirmed', async () => {
    current = { status: 200, body: awaiting('BUYER') }
    showPage()
    await screen.findByRole('button', { name: confirm })
    save = () => {
      current = { status: 200, body: awaiting('BUYER', '2099-01-25') }
      return refuse(409, 'ORDER_CHANGED')
    }
    await click(confirm)

    expect(await screen.findByText(/this order was changed in the meantime/)).toBeInTheDocument()
    expect(await screen.findByText('Sun 25 Jan 2099')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: confirm })).toBeEnabled()
  })

  it('does not let the buyer confirm a date that is over', async () => {
    current = { status: 200, body: awaiting('BUYER', daysAfter(today, -1)) }
    showPage()

    expect(await screen.findByText(/This date is over/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: confirm })).not.toBeInTheDocument()
  })

  it('tells the farmer to suggest another date when the date is over', async () => {
    current = { status: 200, body: awaiting('FARMER', daysAfter(today, -1)) }
    showPage()

    expect(await screen.findByText(/This date is over/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Change the date' })).toBeInTheDocument()
  })

  it('says when the date was over just before the buyer confirmed', async () => {
    current = { status: 200, body: awaiting('BUYER') }
    showPage()
    await screen.findByRole('button', { name: confirm })
    save = () => refuse(409, 'CONFLICT')
    await click(confirm)

    expect(await screen.findByText(/This date is over/)).toBeInTheDocument()
  })

  it('does not say that the date is over when another conflict stops the farmer', async () => {
    showPage()
    save = () => refuse(409, 'CONFLICT')
    await chooseDate(daysAfter(today, 3))
    await click(send)

    expect(await screen.findByText(/The date could not be saved/)).toBeInTheDocument()
    expect(screen.queryByText(/This date is over/)).not.toBeInTheDocument()
  })

  it('does not say that the date is over for a conflict it does not know', async () => {
    current = { status: 200, body: awaiting('BUYER') }
    showPage()
    await screen.findByRole('button', { name: confirm })
    save = () => refuse(409, 'SOMETHING_NEW')
    await click(confirm)

    expect(await screen.findByText(/The date could not be saved/)).toBeInTheDocument()
    expect(screen.queryByText(/This date is over/)).not.toBeInTheDocument()
  })

  it('loads only the lists again after saving, because the answer has the new order', async () => {
    current = { status: 200, body: awaiting('BUYER') }
    const client = showPage()
    await screen.findByRole('button', { name: confirm })
    const list = orderKeys.mine(undefined, 0)
    client.setQueryData(list, { items: [], totalItems: 0 })
    save = saves(ready('BUYER'))
    await click(confirm)

    await screen.findByText(/You confirmed the collection date/)
    await waitFor(() => expect(client.getQueryState(list)?.isInvalidated).toBe(true))
    expect(client.isFetching()).toBe(0)
    expect(loads).toBe(1)
  })

  it('does not guess who sells when the server does not say it', async () => {
    current = { status: 200, body: { ...accepted, order: { ...order, side: undefined } } }
    showPage()

    expect(await screen.findByText('Test district')).toBeInTheDocument()
    expect(screen.queryByText('You sell')).not.toBeInTheDocument()
    expect(screen.queryByText('You buy')).not.toBeInTheDocument()
    const forTheFarmer = i18n.t('marketplace:orders.next.FARMER.OFFER_ACCEPTED')
    expect(screen.queryByText(forTheFarmer)).not.toBeInTheDocument()
  })

  it('keeps the form and the date when saving fails', async () => {
    showPage()
    const date = daysAfter(today, 3)
    await chooseDate(date)
    await click(send)

    expect(await screen.findByText(/The date could not be saved/)).toBeInTheDocument()
    expect(await dateField()).toHaveValue(date)
    save = saves(awaiting('FARMER'))
    await click(send)
    expect(await screen.findByText(/Your date was saved/)).toBeInTheDocument()
  })

  it('marks a date that only the server refused', async () => {
    showPage()
    save = () => refuse(400, 'VALIDATION_FAILED', 'collectionDate')
    await chooseDate(daysAfter(today, 3))
    await click(send)

    expect(
      await screen.findByText('Choose a day from today to 365 days from now.'),
    ).toBeInTheDocument()
    expect(await dateField()).toHaveAttribute('aria-invalid', 'true')
  })

  it('cannot be sent twice', async () => {
    showPage()
    let finish: (answer: Answer) => void = () => undefined
    save = () => new Promise<Answer>((resolve) => (finish = resolve))
    await chooseDate(daysAfter(today, 3))
    await click(send)

    expect(await screen.findByRole('button', { name: 'Saving…' })).toBeDisabled()
    finish(saves(awaiting('FARMER'))())
    expect(await screen.findByText(/Your date was saved/)).toBeInTheDocument()
    expect(sent).toHaveLength(1)
  })

  it('explains an order that is not mine or does not exist', async () => {
    current = refuse(404, 'NOT_FOUND')
    showPage()
    expect(await screen.findByText('This order was not found')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Back to My orders' })).toHaveAttribute(
      'href',
      '/market/orders',
    )
  })

  it('does not ask the server for an address without a valid ID', async () => {
    current = { status: 500, body: {} }
    showPage('abc')
    expect(await screen.findByText('This order was not found')).toBeInTheDocument()
  })

  it('asks to sign in after a 403', async () => {
    current = refuse(403, 'FORBIDDEN')
    showPage()
    expect(await screen.findByText('Sign in to see your orders')).toBeInTheDocument()
  })

  it('keeps the order on screen when only a reload fails', async () => {
    const client = showPage()
    await screen.findByRole('heading', { name: 'Test beans' })
    current = { status: 500, body: {} }
    await client.invalidateQueries()

    expect(await screen.findByText(/This order may be old/)).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Test beans' })).toBeInTheDocument()
    current = { status: 200, body: accepted }
    await click('Try again')
    await waitFor(() => expect(screen.queryByText(/This order may be old/)).not.toBeInTheDocument())
  })
})
