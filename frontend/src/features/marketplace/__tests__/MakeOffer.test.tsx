import { onlineManager, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import i18n from '../../../i18n'
import { daysAfter, todayInSriLanka } from '../../../lib/format'
import type { FoundListing } from '../api/queries'
import { marketplaceRoutes } from '../routes'

// Made-up listing
const beans: FoundListing = {
  id: 7,
  listingKind: 'HARVESTED',
  crop: { nameEn: 'Test beans', nameSi: 'බෝංචි' },
  quantityAvailable: 60,
  minOrderQuantity: 10,
  unit: { nameEn: 'Kilogram' },
  unitKind: 'WEIGHT',
  readyDate: '2020-12-20',
  district: { nameEn: 'Kandy' },
}
const today = todayInSriLanka()
const lastDay = daysAfter(today, 7)
const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

let listing: FoundListing
let searches: number
/** The offers that were sent: [path, body] */
let sent: [string, unknown][]
let answer: () => Response

beforeEach(() => {
  listing = beans
  searches = 0
  sent = []
  answer = () =>
    json(201, {
      id: 1,
      listingId: 7,
      pricePerUnit: 150.5,
      quantity: 20,
      unit: beans.unit,
      totalValue: 3010,
      expiresAt: '2020-12-31T18:29:59Z',
      status: 'PENDING',
    })
  vi.stubGlobal('fetch', async (path: string, options: RequestInit) => {
    const { pathname } = new URL(String(path), 'http://localhost')
    if (options.method === 'POST' && pathname.endsWith('/offers')) {
      sent.push([pathname, JSON.parse(String(options.body))])
      return answer()
    }
    if (pathname !== '/api/marketplace/listings') return json(404, { status: 404 })
    searches++
    return json(200, { items: [listing], totalItems: 1, totalPages: 1 })
  })
})

afterEach(async () => {
  vi.unstubAllGlobals()
  onlineManager.setOnline(true)
  await act(() => i18n.changeLanguage('en'))
})

const field = (name: RegExp) => screen.getByLabelText(name)
const click = (name: string) => userEvent.click(screen.getByRole('button', { name }))

async function openForm() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: 'market', children: marketplaceRoutes }], {
    initialEntries: ['/market'],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  await userEvent.click(await screen.findByRole('button', { name: 'Make an offer: Test beans' }))
  // The form is downloaded now
  await screen.findByLabelText(/^Your price/)
}

async function fill({ price = '150.50', quantity = '20', day = lastDay, notes = '' } = {}) {
  await userEvent.type(field(/^Your price/), price)
  await userEvent.type(field(/^Quantity/), quantity)
  await userEvent.type(field(/^Last day/), day)
  if (notes) await userEvent.type(field(/^Notes/), notes)
  await userEvent.click(screen.getByRole('checkbox'))
}

describe('make an offer (ATC-063)', () => {
  it('sends price, quantity, last day and notes, and shows what was sent', async () => {
    await openForm()
    expect(field(/^Your price/)).toHaveFocus()
    expect(
      screen.getByText('60 Kilogram is available. The smallest quantity is 10 Kilogram.'),
    ).toBeInTheDocument()
    await fill({ notes: ' I can collect on Monday. ' })
    await click('Send offer')

    expect(await screen.findByText('Your offer was sent')).toBeInTheDocument()
    expect(sent).toEqual([
      [
        '/api/marketplace/listings/7/offers',
        { pricePerUnit: 150.5, quantity: 20, lastDay, notes: 'I can collect on Monday.' },
      ],
    ])
    expect(screen.getByText(/20 Kilogram for Rs 3,010, open until .*11:59 pm/)).toHaveTextContent(
      'This is not a sale yet',
    )
    expect(screen.queryByRole('button', { name: /^Make an offer/ })).not.toBeInTheDocument()
  })

  it('shows the total and says that it is a buyer offer', async () => {
    await openForm()
    expect(screen.getByText('Buyer offer')).toBeInTheDocument()
    expect(screen.getByText('Enter a price and a quantity to see the total.')).toBeInTheDocument()

    await userEvent.type(field(/^Your price/), '150.50')
    await userEvent.type(field(/^Quantity/), '2.5')
    expect(screen.getByText('Rs 376.25')).toBeInTheDocument()

    await userEvent.type(field(/^Quantity/), 'x')
    expect(screen.queryByText('Rs 376.25')).not.toBeInTheDocument()
  })

  it('shows the terms, and sends nothing until the buyer agrees', async () => {
    await openForm()
    // It opens in a new tab, so the form keeps what the buyer typed
    const terms = screen.getByRole('link', { name: /^Read the full marketplace terms/ })
    expect(terms).toHaveAttribute('target', '_blank')
    await fill()
    await userEvent.click(terms)
    expect(field(/^Your price/)).toHaveValue('150.50')
    await userEvent.click(screen.getByRole('checkbox'))
    await click('Send offer')

    expect(screen.getByRole('checkbox')).toHaveAccessibleDescription(
      'Read the terms and tick this box to send your offer.',
    )
    expect(sent).toEqual([])
  })

  it('says what is missing', async () => {
    await openForm()
    await click('Send offer')

    expect(await screen.findByText('Enter your price.')).toBeInTheDocument()
    expect(screen.getByText('Enter the quantity.')).toBeInTheDocument()
    expect(screen.getByText('Choose the last day of your offer.')).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it.each([
    [{ price: '0' }, 'Enter a price above 0, with up to 2 decimals.'],
    [{ price: '1.005' }, 'Enter a price above 0, with up to 2 decimals.'],
    [{ price: '9999999999' }, /^The total is too small or too large/],
    [{ quantity: '60.001' }, 'Only 60 Kilogram is available. Lower the quantity.'],
    [{ quantity: '9.999' }, 'The smallest quantity is 10 Kilogram. Enter more.'],
    [{ quantity: '-1' }, 'Enter a number above 0, with up to 3 decimals.'],
    [{ day: daysAfter(today, -1) }, 'Choose a day from today to 30 days from now.'],
    [{ day: daysAfter(today, 31) }, 'Choose a day from today to 30 days from now.'],
  ])('refuses %j', async (values, message) => {
    await openForm()
    await fill(values)
    await click('Send offer')

    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it('takes only whole numbers for pieces', async () => {
    listing = { ...beans, unit: { nameEn: 'Piece' }, unitKind: 'COUNT', minOrderQuantity: null }
    await openForm()
    expect(screen.getByText('60 Piece is available.')).toBeInTheDocument()
    await fill({ quantity: '2.5' })
    await click('Send offer')

    expect(
      await screen.findByText('Pieces must be a whole number, for example 12.'),
    ).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it.each([
    [400, 'VALIDATION_FAILED', /^The server did not accept the offer/],
    [403, 'FORBIDDEN', /^Only buyers can send offers/],
    [404, 'NOT_FOUND', /^This produce is not for sale any more/],
    [409, 'OFFER_EXISTS', /^You already have an open offer/],
    [409, 'OWN_LISTING', /^This is your own listing/],
    [500, 'INTERNAL_ERROR', /^Your offer could not be sent/],
  ])('explains the answer %i %s and keeps the form', async (status, code, message) => {
    answer = () => json(status, { status, code })
    await openForm()
    await fill()
    await click('Send offer')

    expect(await screen.findByRole('alert')).toHaveTextContent(message)
    expect(field(/^Your price/)).toHaveValue('150.50')
  })

  it('loads the listing again when less is left now', async () => {
    answer = () => json(409, { status: 409, code: 'CONFLICT' })
    await openForm()
    await fill()
    listing = { ...beans, quantityAvailable: 15 }
    await click('Send offer')

    expect(await screen.findByText(/^15 Kilogram is available/)).toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent(/^Your offer was not sent, because less/)
    expect(searches).toBe(2)
    await click('Send offer')
    expect(
      await screen.findByText('Only 15 Kilogram is available. Lower the quantity.'),
    ).toBeInTheDocument()
    expect(sent).toHaveLength(1)
  })

  it('says what is wrong when the farmer raised the smallest quantity', async () => {
    answer = () =>
      json(400, {
        status: 400,
        code: 'VALIDATION_FAILED',
        errors: [{ field: 'quantity', message: 'The smallest quantity for this listing is 30.' }],
      })
    await openForm()
    await fill()
    listing = { ...beans, minOrderQuantity: 30 }
    await click('Send offer')

    expect(await screen.findByText(/The smallest quantity is 30 Kilogram\.$/)).toBeInTheDocument()
    await waitFor(() =>
      expect(field(/^Quantity/)).toHaveAccessibleDescription(
        /The smallest quantity is 30 Kilogram\. Enter more\./,
      ),
    )
    expect(screen.getByRole('alert')).toHaveTextContent(/^The server did not accept the offer/)
    expect(field(/^Your price/)).toHaveValue('150.50')
    expect(field(/^Your price/)).not.toHaveAccessibleDescription(/did not accept/)

    answer = () => json(201, { id: 1, unit: beans.unit, expiresAt: '2020-12-31T18:29:59Z' })
    await userEvent.clear(field(/^Quantity/))
    await userEvent.type(field(/^Quantity/), '30')
    await click('Send offer')
    expect(await screen.findByText('Your offer was sent')).toBeInTheDocument()
    expect(sent[1][1]).toMatchObject({ quantity: 30 })
  })

  it('marks a field that only the server refuses', async () => {
    answer = () =>
      json(400, { status: 400, code: 'VALIDATION_FAILED', errors: [{ field: 'lastDay' }] })
    await openForm()
    await fill()
    await click('Send offer')

    await waitFor(() =>
      expect(field(/^Last day/)).toHaveAccessibleDescription(
        /The server did not accept this\. Check it and try again\./,
      ),
    )
    expect(field(/^Quantity/)).not.toHaveAccessibleDescription(/did not accept/)
  })

  it('loads the list again after "not for sale", when the buyer has read the message', async () => {
    answer = () => json(404, { status: 404, code: 'NOT_FOUND' })
    await openForm()
    await fill()
    await click('Send offer')
    expect(await screen.findByText(/^This produce is not for sale any more/)).toBeInTheDocument()
    expect(searches).toBe(1)

    await click('Cancel')
    await waitFor(() => expect(searches).toBe(2))
  })

  it('fails with a message without internet, and does not send the offer later', async () => {
    await openForm()
    await fill()
    act(() => onlineManager.setOnline(false))
    answer = () => {
      throw new TypeError('Failed to fetch')
    }
    await click('Send offer')
    expect(await screen.findByRole('alert')).toHaveTextContent(/^Your offer could not be sent/)

    act(() => onlineManager.setOnline(true))
    await waitFor(() => expect(searches).toBe(2))
    expect(sent).toHaveLength(1)
  })

  it('closes without sending, and the focus goes back to the button', async () => {
    await openForm()
    await click('Cancel')

    expect(screen.getByRole('button', { name: 'Make an offer: Test beans' })).toHaveFocus()
    expect(sent).toEqual([])
  })
})
