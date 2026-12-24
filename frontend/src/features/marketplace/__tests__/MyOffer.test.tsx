import { onlineManager, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { daysAfter, todayInSriLanka } from '../../../lib/format'
import type { Offer } from '../api/mutations'
import type { FoundListing } from '../api/queries'
import { marketplaceRoutes } from '../routes'

// Made-up listing and offer
const beans: FoundListing = {
  id: 7,
  listingKind: 'HARVESTED',
  crop: { nameEn: 'Test beans' },
  quantityAvailable: 60,
  minOrderQuantity: 10,
  unit: { nameEn: 'Kilogram' },
  unitKind: 'WEIGHT',
  readyDate: '2020-12-20',
  district: { nameEn: 'Kandy' },
}
const lastDay = daysAfter(todayInSriLanka(), 7)
const offer: Offer = {
  id: 3,
  listingId: 7,
  pricePerUnit: 150.5,
  quantity: 20,
  unit: beans.unit,
  totalValue: 3010,
  // The end of the last day in Sri Lanka
  expiresAt: `${lastDay}T18:29:59Z`,
  notes: 'I can collect on Monday.',
  status: 'PENDING',
}
const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

/** What the server has: my open offers on the listing */
let open: Offer[]
let mineAnswer: () => Response
/** What was sent: [method, path, body] */
let sent: [string, string, unknown][]
let saveAnswer: () => Response

beforeEach(() => {
  open = [offer]
  mineAnswer = () => json(200, open)
  sent = []
  saveAnswer = () => json(500, { status: 500 })
  vi.stubGlobal(
    'scrollTo',
    vi.fn(() => Promise.resolve()),
  )
  vi.stubGlobal('fetch', async (path: string, options?: RequestInit) => {
    const { pathname } = new URL(String(path), 'http://localhost')
    if (options?.method === 'POST' || options?.method === 'PUT') {
      const body = options.body ? JSON.parse(String(options.body)) : undefined
      sent.push([options.method, pathname, body])
      return saveAnswer()
    }
    if (pathname === '/api/marketplace/listings/7') return json(200, beans)
    if (pathname === '/api/marketplace/listings/7/offers/mine') return mineAnswer()
    return json(404, { status: 404 })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  onlineManager.setOnline(true)
})

async function openPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: 'market', children: marketplaceRoutes }], {
    initialEntries: ['/market/listings/7'],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  await screen.findByRole('heading', { level: 1, name: 'Test beans' })
}

const field = (name: RegExp) => screen.getByLabelText(name)
const button = (name: string) => screen.getByRole('button', { name })
const click = async (name: string) => userEvent.click(await screen.findByRole('button', { name }))
const fact = (label: string) => screen.getByText(label).parentElement as HTMLElement
const retype = async (name: RegExp, text: string) => {
  await userEvent.clear(field(name))
  await userEvent.type(field(name), text)
}

describe('my open offer (ATC-064)', () => {
  it('shows my offer instead of the button for a new one', async () => {
    await openPage()

    expect(await screen.findByRole('heading', { name: 'Your offer' })).toBeInTheDocument()
    expect(screen.getByText('Buyer offer')).toBeInTheDocument()
    expect(fact('Your price for 1 Kilogram')).toHaveTextContent('Rs 150.50')
    expect(fact('Quantity')).toHaveTextContent('20 Kilogram')
    expect(fact('Total')).toHaveTextContent('Rs 3,010')
    expect(fact('Open until')).toHaveTextContent('11:59 pm')
    expect(fact('Notes')).toHaveTextContent('I can collect on Monday.')
    expect(screen.getByText(/^This is not a sale yet/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^Make an offer/ })).not.toBeInTheDocument()
  })

  it.each([401, 403])('offers a new one when the server shows no offers (%i)', async (status) => {
    mineAnswer = () => json(status, { status })
    await openPage()
    expect(await screen.findByRole('button', { name: /^Make an offer/ })).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('says when my offer could not be loaded, and can try again', async () => {
    mineAnswer = () => json(500, { status: 500 })
    await openPage()
    expect(await screen.findByRole('alert')).toHaveTextContent(/^Your offer .* could not be loaded/)
    expect(screen.queryByRole('button', { name: /^Make an offer/ })).not.toBeInTheDocument()

    mineAnswer = () => json(200, open)
    await click('Try again')
    expect(await screen.findByRole('heading', { name: 'Your offer' })).toBeInTheDocument()
  })

  it('shows a new offer after it was sent, ready to change', async () => {
    open = []
    await openPage()
    await click('Make an offer: Test beans')
    await userEvent.type(field(/^Your price/), '150.50')
    await userEvent.type(field(/^Quantity/), '20')
    await userEvent.type(field(/^Last day/), lastDay)
    await userEvent.click(screen.getByRole('checkbox'))
    saveAnswer = () => {
      open = [offer]
      return json(201, offer)
    }
    await click('Send offer')

    const news = await screen.findByText('Your offer was sent.')
    await waitFor(() => expect(document.activeElement).toContainElement(news))
    expect(button('Change offer')).toBeInTheDocument()
    expect(sent.map(([method, path]) => [method, path])).toEqual([
      ['POST', '/api/marketplace/listings/7/offers'],
    ])
  })

  it('changes the offer, starting from the current values', async () => {
    await openPage()
    await click('Change offer')
    expect(field(/^Your price/)).toHaveValue('150.5')
    expect(field(/^Quantity/)).toHaveValue('20')
    expect(field(/^Last day/)).toHaveValue(lastDay)
    expect(field(/^Notes/)).toHaveValue('I can collect on Monday.')
    // The terms were accepted with the first offer (ATC-068)
    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument()

    await retype(/^Your price/, '160')
    await userEvent.clear(field(/^Notes/))
    saveAnswer = () => {
      open = [{ ...offer, pricePerUnit: 160, totalValue: 3200, notes: null }]
      return json(200, open[0])
    }
    await click('Save changes')

    const news = await screen.findByText('Your offer was changed.')
    await waitFor(() => expect(document.activeElement).toContainElement(news))
    expect(sent).toEqual([
      [
        'PUT',
        '/api/marketplace/offers/3',
        { pricePerUnit: 160, quantity: 20, lastDay, notes: null },
      ],
    ])
    expect(fact('Total')).toHaveTextContent('Rs 3,200')
    expect(screen.queryByText('Notes')).not.toBeInTheDocument()
  })

  it('checks a change like a new offer', async () => {
    await openPage()
    await click('Change offer')
    await retype(/^Quantity/, '61')
    await click('Save changes')

    expect(
      await screen.findByText('Only 60 Kilogram is available. Lower the quantity.'),
    ).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it.each([
    [404, 'NOT_FOUND', /cannot be changed.*You can still withdraw it/],
    [409, 'CONFLICT', /^Your offer was not changed, because less/],
    [500, 'INTERNAL_ERROR', /^Your offer could not be changed/],
  ])('explains the answer %i %s to a change and keeps the form', async (status, code, message) => {
    await openPage()
    await click('Change offer')
    await retype(/^Your price/, '160')
    saveAnswer = () => json(status, { status, code })
    await click('Save changes')

    expect(await screen.findByRole('alert')).toHaveTextContent(message)
    expect(field(/^Your price/)).toHaveValue('160')
  })

  it('withdraws the offer only after asking', async () => {
    await openPage()
    await click('Withdraw offer')
    expect(screen.getByText(/^The farmer cannot accept a withdrawn offer/)).toBeInTheDocument()
    expect(button('Keep my offer')).toHaveFocus()
    expect(sent).toEqual([])

    saveAnswer = () => {
      open = []
      return json(200, { ...offer, status: 'WITHDRAWN' })
    }
    await click('Yes, withdraw')
    const news = await screen.findByText(/^Your offer was withdrawn/)
    await waitFor(() => expect(document.activeElement).toContainElement(news))
    expect(sent).toEqual([['POST', '/api/marketplace/offers/3/withdraw', undefined]])
    expect(button('Make an offer: Test beans')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Your offer' })).not.toBeInTheDocument()
  })

  it('says when withdrawing failed, and the offer stays', async () => {
    await openPage()
    await click('Withdraw offer')
    await click('Yes, withdraw')

    expect(await screen.findByText(/^Your offer could not be withdrawn/)).toBeInTheDocument()
    expect(button('Yes, withdraw')).toBeEnabled()
  })

  it.each([
    ['Change offer', 'Cancel'],
    ['Withdraw offer', 'Keep my offer'],
  ])('%s can be cancelled, and the focus goes back to it', async (start, cancel) => {
    await openPage()
    await click(start)
    await click(cancel)

    expect(button(start)).toHaveFocus()
    expect(sent).toEqual([])
  })

  it.each([
    ['Change offer', 'Save changes'],
    ['Withdraw offer', 'Yes, withdraw'],
  ])('%s says when the offer is not open any more', async (start, confirm) => {
    await openPage()
    await click(start)
    saveAnswer = () => {
      open = []
      return json(409, { status: 409, code: 'OFFER_CLOSED' })
    }
    await click(confirm)

    expect(await screen.findByText(/^This offer is not open any more/)).toBeInTheDocument()
    expect(button('Make an offer: Test beans')).toBeInTheDocument()
  })

  it('does not send a withdrawal later when there is no internet', async () => {
    await openPage()
    await click('Withdraw offer')
    act(() => onlineManager.setOnline(false))
    saveAnswer = () => {
      throw new TypeError('Failed to fetch')
    }
    await click('Yes, withdraw')
    expect(await screen.findByText(/^Your offer could not be withdrawn/)).toBeInTheDocument()

    act(() => onlineManager.setOnline(true))
    expect(sent).toHaveLength(1)
  })
})
