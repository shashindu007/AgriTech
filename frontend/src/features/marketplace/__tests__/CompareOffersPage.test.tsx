import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Listing, ReceivedOffer } from '../api/queries'
import { CompareOffersPage } from '../pages/CompareOffersPage'

// Made-up crops and prices only (docs/rules/README.md)
const listing: Listing = {
  id: 7,
  listingKind: 'HARVESTED',
  crop: { nameEn: 'Test beans' },
  quantityTotal: 60,
  quantityAvailable: 40,
  unit: { nameEn: 'Kilogram' },
  askingPricePerUnit: 180,
  status: 'ACTIVE',
}
// In the order of the server: the highest total first
const offers: ReceivedOffer[] = [
  {
    id: 31,
    number: 1,
    pricePerUnit: 100,
    quantity: 40,
    totalValue: 4000,
    expiresAt: '2099-01-20T18:29:59Z',
    notes: 'Test pickup on Monday',
  },
  {
    id: 33,
    number: 3,
    pricePerUnit: 150.5,
    quantity: 20.5,
    totalValue: 3085.25,
    expiresAt: '2099-01-10T18:29:59Z',
  },
  {
    id: 32,
    number: 2,
    pricePerUnit: 50,
    quantity: 45,
    totalValue: 2250,
    expiresAt: '2099-01-05T18:29:59Z',
  },
]

let status: number
let answer: { listing: Listing; offers: ReceivedOffer[] }
let asked: string[]

beforeEach(() => {
  status = 200
  answer = { listing, offers }
  asked = []
  vi.stubGlobal('fetch', async (path: string) => {
    asked.push(String(path))
    return new Response(JSON.stringify(status === 200 ? answer : { status }), { status })
  })
})

function showPage(address = '/market/listings/7/offers') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(
    [{ path: '/market/listings/:id/offers', element: <CompareOffersPage /> }],
    { initialEntries: [address] },
  )
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return { client, router }
}

const table = () => screen.findByRole('table', { name: 'Offers on this listing' })

/** The numbers of the offers from top to bottom */
const order = async () =>
  within(await table())
    .getAllByRole('row')
    .slice(1)
    .map((row) => within(row).getAllByRole('cell')[0].textContent)

const rowOf = async (number: string) => {
  const rows = within(await table()).getAllByRole('row')
  return rows.find((row) => within(row).queryAllByRole('cell')[0]?.textContent === number)!
}

describe('CompareOffersPage', () => {
  it('marks only a buyer whom the server says is verified', async () => {
    answer = { listing, offers: [{ ...offers[0], buyerVerified: true }, offers[1]] }
    showPage()

    expect(within(await rowOf('1')).getByText('Verified')).toBeInTheDocument()
    expect(within(await rowOf('3')).getByText('Not verified')).toBeInTheDocument()
  })

  it('shows the terms of every offer in the unit of the listing', async () => {
    showPage()

    const row = await rowOf('3')
    expect(within(row).getByText('Rs 150.50')).toBeInTheDocument()
    expect(within(row).getByText('20.5 Kilogram')).toBeInTheDocument()
    expect(within(row).getByText('Rs 3,085.25')).toBeInTheDocument()
    expect(within(row).getByText(/10 Jan 2099, 11:59 pm/)).toBeInTheDocument()
    expect(within(row).getByText('Not verified')).toBeInTheDocument()
    expect(within(row).getByText('No notes')).toBeInTheDocument()
    expect(within(await rowOf('1')).getByText('Test pickup on Monday')).toBeInTheDocument()
    expect(
      within(await table()).getByRole('columnheader', { name: 'Price for 1 Kilogram' }),
    ).toBeInTheDocument()
    expect(asked).toEqual(['/api/marketplace/listings/7/offers'])
  })

  it('shows the listing, and that these prices are offers', async () => {
    showPage()

    expect(await screen.findByRole('heading', { name: 'Test beans' })).toBeInTheDocument()
    expect(screen.getByText('40 Kilogram is left to sell.')).toBeInTheDocument()
    expect(screen.getByText('Rs 180')).toBeInTheDocument()
    expect(screen.getByText('3 open offers')).toBeInTheDocument()
    expect(screen.getByText(/not sales yet/)).toBeInTheDocument()
  })

  it('marks only an offer for more than what is left', async () => {
    showPage()

    expect(within(await rowOf('2')).getByText('More than what is left')).toBeInTheDocument()
    expect(screen.getAllByText('More than what is left')).toHaveLength(1)
  })

  it('sorts by total first, and in the order the farmer chooses', async () => {
    const { router } = showPage()
    expect(await order()).toEqual(['1', '3', '2'])

    const sort = screen.getByLabelText('Sort by')
    await userEvent.selectOptions(sort, 'Highest price for 1 Kilogram')
    expect(await order()).toEqual(['3', '1', '2'])
    await userEvent.selectOptions(sort, 'Largest quantity')
    expect(await order()).toEqual(['2', '1', '3'])
    await userEvent.selectOptions(sort, 'Ends first')
    expect(await order()).toEqual(['2', '3', '1'])
    expect(router.state.location.search).toBe('?sort=ENDS')
  })

  it('reads the order from the address, and ignores one it does not know', async () => {
    showPage('/market/listings/7/offers?sort=PRICE')
    expect(await order()).toEqual(['3', '1', '2'])
  })

  it('uses the highest total for an unknown order', async () => {
    showPage('/market/listings/7/offers?sort=NAME')
    expect(await order()).toEqual(['1', '3', '2'])
  })

  it('puts the older one of two equal offers first', async () => {
    answer = {
      listing,
      offers: [
        { ...offers[0], id: 42, number: 2 },
        { ...offers[0], id: 41, number: 1 },
      ],
    }
    showPage()
    expect(await order()).toEqual(['1', '2'])
  })

  it('says when there are no open offers', async () => {
    answer = { listing, offers: [] }
    showPage()

    expect(await screen.findByText('No open offers yet')).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Sort by')).not.toBeInTheDocument()
  })

  it('says when the listing is not for sale any more', async () => {
    answer = { listing: { ...listing, status: 'CLOSED' }, offers }
    showPage()

    expect(await screen.findByText(/not for sale now/)).toBeInTheDocument()
  })

  it('says when the listing is not found or not mine', async () => {
    status = 404
    showPage()

    expect(await screen.findByText('This listing was not found')).toBeInTheDocument()
  })

  it('does not ask the server for an address without a valid ID', () => {
    showPage('/market/listings/abc/offers')

    expect(screen.getByText('This listing was not found')).toBeInTheDocument()
    expect(asked).toEqual([])
  })

  it.each([401, 403])('asks to sign in as a farmer (%i)', async (code) => {
    status = code
    showPage()

    expect(await screen.findByText('Sign in as a farmer')).toBeInTheDocument()
  })

  it('can try again after an error', async () => {
    status = 500
    showPage()
    expect(await screen.findByText('The offers could not be loaded')).toBeInTheDocument()

    status = 200
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await order()).toEqual(['1', '3', '2'])
    expect(screen.queryByText('The offers could not be loaded')).not.toBeInTheDocument()
  })

  it('keeps the offers when only a reload fails, and says they may be old', async () => {
    const { client } = showPage()
    await table()

    status = 500
    await client.refetchQueries()

    expect(await screen.findByText(/These offers may be old/)).toBeInTheDocument()
    expect(await order()).toEqual(['1', '3', '2'])
  })
})

describe('the time of an offer (ATC-067)', () => {
  /** Noon on 5 January in Sri Lanka, the last day of offer 2 */
  beforeEach(() => {
    answer = { listing, offers: offers.map((offer) => ({ ...offer, quantity: 10 })) }
    vi.useFakeTimers({ shouldAdvanceTime: true, now: new Date('2099-01-05T06:30:00Z') })
  })
  afterEach(() => {
    vi.useRealTimers()
  })

  it('marks only the offers that end today', async () => {
    showPage()

    expect(within(await rowOf('2')).getByText('Ends today')).toBeInTheDocument()
    expect(screen.getAllByText('Ends today')).toHaveLength(1)
    expect(screen.queryByText('Expired')).not.toBeInTheDocument()
  })

  it('goes by the day in Sri Lanka', async () => {
    // Still 4 January in London, but already the 5th in Sri Lanka
    vi.setSystemTime(new Date('2099-01-04T18:31:00Z'))
    showPage()

    expect(within(await rowOf('2')).getByText('Ends today')).toBeInTheDocument()
  })

  it('takes the buttons away when the time runs out on the open page', async () => {
    vi.setSystemTime(new Date('2099-01-05T18:29:30Z'))
    showPage()
    expect(
      within(await rowOf('2')).getByRole('button', { name: 'Accept offer 2' }),
    ).toBeInTheDocument()
    expect(screen.getByText('3 open offers')).toBeInTheDocument()

    act(() => {
      vi.advanceTimersByTime(60_000)
    })

    const row = within(await rowOf('2'))
    expect(row.getByText('Expired')).toBeInTheDocument()
    expect(row.queryByText('Ends today')).not.toBeInTheDocument()
    expect(row.getByText('Not possible any more')).toBeInTheDocument()
    expect(row.queryByRole('button')).not.toBeInTheDocument()
    expect(within(await rowOf('1')).getAllByRole('button')).toHaveLength(2)
    expect(screen.getByText('2 open offers')).toBeInTheDocument()
  })
})
