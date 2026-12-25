import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Listing, ReceivedOffer } from '../api/queries'
import { CompareOffersPage } from '../pages/CompareOffersPage'

// Made-up crops and prices only (docs/rules/README.md)
const listing: Listing = {
  id: 7,
  crop: { nameEn: 'Test beans' },
  quantityTotal: 60,
  quantityAvailable: 40,
  unit: { nameEn: 'Kilogram' },
  status: 'ACTIVE',
}
const first: ReceivedOffer = {
  id: 31,
  number: 1,
  pricePerUnit: 100,
  quantity: 40,
  totalValue: 4000,
  expiresAt: '2099-01-20T18:29:59Z',
  notes: 'Test pickup on Monday',
  revisionNo: 1,
}
const second: ReceivedOffer = {
  id: 32,
  number: 2,
  pricePerUnit: 150.5,
  quantity: 20.5,
  totalValue: 3085.25,
  expiresAt: '2099-01-10T18:29:59Z',
  revisionNo: 3,
}

type Answer = { status: number; body: unknown }

/** What the server has now */
let current: { listing: Listing; offers: ReceivedOffer[] }
let sent: { path: string; body: unknown }[]
/** Answers an accept or a reject. It may change what the server has. */
let answer: (path: string) => Answer | Promise<Answer>

const refuse = (status: number, code: string) => ({ status, body: { status, code } })

beforeEach(() => {
  current = { listing, offers: [first, second] }
  sent = []
  answer = () => ({ status: 200, body: {} })
  vi.stubGlobal('fetch', async (address: string, init?: RequestInit) => {
    const path = String(address)
    if (init?.method !== 'POST') return new Response(JSON.stringify(current), { status: 200 })
    sent.push({ path, body: JSON.parse(String(init.body)) })
    const { status, body } = await answer(path)
    return new Response(JSON.stringify(body), { status })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

async function showPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(
    [{ path: '/market/listings/:id/offers', element: <CompareOffersPage /> }],
    { initialEntries: ['/market/listings/7/offers'] },
  )
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  await screen.findByRole('table')
  return client
}

const button = (name: string) => screen.getByRole('button', { name })
const click = (name: string) => userEvent.click(button(name))
const accept = 'I agree to the terms, accept'

describe('Accept or reject an offer (ATC-066)', () => {
  it('shows the terms of the offer and of the marketplace, and saves nothing yet', async () => {
    await showPage()
    await click('Accept offer 2')

    const step = screen.getByRole('group', { name: 'Accept offer 2?' })
    expect(step).toHaveFocus()
    expect(within(step).getByText('Rs 150.50')).toBeInTheDocument()
    expect(within(step).getByText('20.5 Kilogram')).toBeInTheDocument()
    expect(within(step).getByText('Rs 3,085.25')).toBeInTheDocument()
    expect(within(step).getByText(/10 Jan 2099/)).toBeInTheDocument()
    expect(within(step).getByText('Not verified')).toBeInTheDocument()
    expect(within(step).getByText('No notes')).toBeInTheDocument()
    expect(within(step).getByText(/not an auction/)).toBeInTheDocument()
    expect(within(step).getByRole('link', { name: /full marketplace terms/ })).toBeInTheDocument()
    expect(within(step).getByText(/20.5 Kilogram is kept for this buyer/)).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it('accepts the version on the screen, and shows what is left', async () => {
    await showPage()
    answer = () => {
      current = { listing: { ...listing, quantityAvailable: 19.5 }, offers: [first] }
      return { status: 200, body: { id: 32, status: 'ACCEPTED', orderId: 5 } }
    }
    await click('Accept offer 2')
    await click(accept)

    const news = await screen.findByText(/You accepted offer 2\. 20\.5 Kilogram is kept/)
    expect(news.closest('[tabindex="-1"]')).toHaveFocus()
    expect(sent).toEqual([{ path: '/api/marketplace/offers/32/accept', body: { revisionNo: 3 } }])
    expect(screen.getByRole('link', { name: 'See the order' })).toHaveAttribute(
      'href',
      '/market/orders/5',
    )
    expect(screen.queryByRole('button', { name: 'Reject offer 2' })).not.toBeInTheDocument()
    expect(await screen.findByText('19.5 Kilogram is left to sell.')).toBeInTheDocument()
    // The other offer asks for more than that
    expect(screen.queryByRole('button', { name: 'Accept offer 1' })).not.toBeInTheDocument()
    expect(button('Reject offer 1')).toBeInTheDocument()
  })

  it('rejects an offer after a confirm step without the marketplace terms', async () => {
    await showPage()
    answer = () => {
      current = { listing, offers: [second] }
      return { status: 200, body: { id: 31, status: 'REJECTED' } }
    }
    await click('Reject offer 1')
    expect(screen.getByRole('group', { name: 'Reject offer 1?' })).toHaveFocus()
    expect(screen.getByText('Test pickup on Monday')).toBeInTheDocument()
    expect(screen.queryByText(/not an auction/)).not.toBeInTheDocument()
    expect(sent).toEqual([])

    await click('Yes, reject')

    expect(await screen.findByText('You rejected offer 1.')).toBeInTheDocument()
    expect(sent).toEqual([{ path: '/api/marketplace/offers/31/reject', body: { revisionNo: 1 } }])
    expect(screen.queryByRole('button', { name: 'Accept offer 1' })).not.toBeInTheDocument()
  })

  it.each(['Accept', 'Reject'])('goes back to the button without saving (%s)', async (name) => {
    await showPage()
    await click(`${name} offer 2`)
    await click('Go back')

    expect(button(`${name} offer 2`)).toHaveFocus()
    expect(sent).toEqual([])
  })

  it('cannot be sent twice while it is saving', async () => {
    let finish = (_: Answer) => {}
    answer = () => new Promise<Answer>((resolve) => (finish = resolve))
    await showPage()
    await click('Accept offer 1')
    await click(accept)

    expect(button('Saving…')).toBeDisabled()
    expect(button('Go back')).toBeDisabled()
    finish({ status: 200, body: {} })
    expect(await screen.findByText(/You accepted offer 1/)).toBeInTheDocument()
    expect(sent).toHaveLength(1)
  })

  it('shows the new terms when the buyer changed the offer', async () => {
    await showPage()
    answer = () => {
      current = {
        listing,
        offers: [first, { ...second, pricePerUnit: 90, totalValue: 1845, revisionNo: 4 }],
      }
      return refuse(409, 'OFFER_CHANGED')
    }
    await click('Accept offer 2')
    await click(accept)

    expect(await screen.findByText(/the buyer changed offer 2/)).toBeInTheDocument()
    expect(await screen.findByText('Rs 1,845')).toBeInTheDocument()

    answer = () => ({ status: 200, body: {} })
    await click('Accept offer 2')
    await click(accept)
    await waitFor(() => expect(sent).toHaveLength(2))
    expect(sent[1].body).toEqual({ revisionNo: 4 })
  })

  it('keeps the version the farmer opened, also when the list loads again', async () => {
    const client = await showPage()
    await click('Accept offer 2')
    current = { listing, offers: [first, { ...second, pricePerUnit: 1, revisionNo: 4 }] }
    await client.refetchQueries()

    expect(screen.getByText('Rs 150.50')).toBeInTheDocument()
    await click(accept)

    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0].body).toEqual({ revisionNo: 3 })
  })

  it('says when the offer is not open any more', async () => {
    await showPage()
    answer = () => {
      current = { listing, offers: [first] }
      return refuse(409, 'OFFER_CLOSED')
    }
    await click('Reject offer 2')
    await click('Yes, reject')

    expect(await screen.findByText(/Offer 2 is not open any more/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Reject offer 2' })).not.toBeInTheDocument()
  })

  it('says when too little is left', async () => {
    await showPage()
    answer = () => {
      current = { ...current, listing: { ...listing, quantityAvailable: 10 } }
      return refuse(409, 'CONFLICT')
    }
    await click('Accept offer 2')
    await click(accept)

    expect(await screen.findByText(/Offer 2 was not accepted/)).toBeInTheDocument()
    expect(await screen.findByText('10 Kilogram is left to sell.')).toBeInTheDocument()
  })

  it('stays on the step after another error, to try again', async () => {
    await showPage()
    answer = () => refuse(500, 'INTERNAL_ERROR')
    await click('Accept offer 2')
    await click(accept)
    expect(await screen.findByText(/Your answer could not be saved/)).toBeInTheDocument()

    answer = () => ({ status: 200, body: {} })
    await click(accept)

    expect(await screen.findByText(/You accepted offer 2/)).toBeInTheDocument()
  })

  it('has no accept button when too little is left or the listing is closed', async () => {
    current = { listing: { ...listing, quantityAvailable: 30 }, offers: [first, second] }
    const client = await showPage()
    expect(screen.queryByRole('button', { name: 'Accept offer 1' })).not.toBeInTheDocument()
    expect(button('Accept offer 2')).toBeInTheDocument()

    current = { listing: { ...listing, status: 'CLOSED' }, offers: [first, second] }
    await client.refetchQueries()

    await waitFor(() =>
      expect(screen.queryByRole('button', { name: 'Accept offer 2' })).not.toBeInTheDocument(),
    )
    expect(button('Reject offer 1')).toBeInTheDocument()
    expect(button('Reject offer 2')).toBeInTheDocument()
  })

  it('still says what happened after the last offer', async () => {
    current = { listing, offers: [second] }
    await showPage()
    answer = () => {
      current = { listing, offers: [] }
      return { status: 200, body: {} }
    }
    await click('Reject offer 2')
    await click('Yes, reject')

    expect(await screen.findByText('You rejected offer 2.')).toBeInTheDocument()
    expect(screen.getByText('No open offers yet')).toBeInTheDocument()
  })
})
