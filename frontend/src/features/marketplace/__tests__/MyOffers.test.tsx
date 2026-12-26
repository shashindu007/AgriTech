import { onlineManager, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { MyOffer } from '../api/queries'
import { OFFER_STATUSES } from '../hooks/useOffersAddress'
import { buyerRoutes } from '../routes'

// Made-up offers
const offer: MyOffer = {
  id: 3,
  listingId: 7,
  crop: { nameEn: 'Test beans' },
  variety: { nameEn: 'Test bush' },
  district: { nameEn: 'Kandy' },
  pricePerUnit: 150.5,
  quantity: 20,
  unit: { nameEn: 'Kilogram' },
  totalValue: 3010,
  expiresAt: '2020-12-28T18:29:59Z',
  notes: 'I can collect on Monday.',
  status: 'PENDING',
  endsSoon: false,
  listingForSale: true,
  canOfferAgain: false,
}
const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

/** What the server has */
let offers: MyOffer[]
/** The questions of the page, for example "status=PENDING&page=0" */
let asked: string[]
let sent: string[]
let withdrawAnswer: () => Response
let listAnswer: ((params: URLSearchParams) => Response | Promise<Response>) | undefined

function list(params: URLSearchParams, size = 20) {
  const page = Number(params.get('page'))
  const found = offers.filter((each) => each.status === params.get('status'))
  return json(200, {
    items: found.slice(page * size, (page + 1) * size),
    page,
    size,
    totalItems: found.length,
    totalPages: Math.ceil(found.length / size),
    counts: OFFER_STATUSES.map((status) => ({
      status,
      count: offers.filter((each) => each.status === status).length,
    })),
  })
}

beforeEach(() => {
  offers = [offer]
  asked = []
  sent = []
  listAnswer = undefined
  withdrawAnswer = () => {
    offers = offers.map((each) => (each.id === 3 ? { ...each, status: 'WITHDRAWN' } : each))
    return json(200, offers[0])
  }
  vi.stubGlobal(
    'scrollTo',
    vi.fn(() => Promise.resolve()),
  )
  vi.stubGlobal('fetch', async (path: string, options?: RequestInit) => {
    const { pathname, searchParams } = new URL(String(path), 'http://localhost')
    if (options?.method === 'POST') {
      sent.push(pathname)
      return withdrawAnswer()
    }
    if (pathname === '/api/marketplace/offers/mine') {
      asked.push(searchParams.toString())
      return listAnswer ? listAnswer(searchParams) : list(searchParams)
    }
    return json(404, { status: 404 })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  onlineManager.setOnline(true)
})

function openPage(address = '/market/offers') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: 'market', children: buyerRoutes }], {
    initialEntries: [address],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

const click = async (name: string) => userEvent.click(await screen.findByRole('button', { name }))
const fact = (label: string) => screen.getByText(label).parentElement as HTMLElement
const card = () => screen.findByRole('heading', { name: 'Test beans' })

describe('my offers (ATC-073)', () => {
  it('opens on the pending offers, with the facts of each one', async () => {
    openPage()

    expect(await card()).toBeInTheDocument()
    expect(asked).toEqual(['status=PENDING&page=0'])
    expect(screen.getByRole('heading', { level: 1, name: 'My offers' })).toBeInTheDocument()
    expect(screen.getByText('Buyer offer')).toBeInTheDocument()
    expect(screen.getByText('Test bush · Kandy')).toBeInTheDocument()
    expect(fact('Your price for 1 Kilogram')).toHaveTextContent('Rs 150.50')
    expect(fact('Quantity')).toHaveTextContent('20 Kilogram')
    expect(fact('Total')).toHaveTextContent('Rs 3,010')
    expect(fact('Open until')).toHaveTextContent('11:59 pm')
    expect(fact('Notes')).toHaveTextContent('I can collect on Monday.')
    expect(screen.getByText(/^This is not a sale yet/)).toBeInTheDocument()
    expect(screen.queryByText('Ends soon')).not.toBeInTheDocument()
  })

  it('shows how many offers there are in every status', async () => {
    offers = [offer, { ...offer, id: 4, status: 'EXPIRED' }, { ...offer, id: 5, status: 'EXPIRED' }]
    openPage()

    const buttons = within(await screen.findByRole('group', { name: 'Show offers by status' }))
    expect(buttons.getAllByRole('button').map((each) => each.textContent)).toEqual([
      'Pending · 1',
      'Accepted · 0',
      'Rejected · 0',
      'Expired · 2',
      'Withdrawn · 0',
    ])
    expect(buttons.getByRole('button', { name: 'Pending · 1' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
  })

  it('keeps the chosen status in the address', async () => {
    offers = [offer, { ...offer, id: 4, status: 'REJECTED', crop: { nameEn: 'Test carrots' } }]
    const router = openPage()
    await click('Rejected · 1')

    expect(await screen.findByRole('heading', { name: 'Test carrots' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Test beans' })).not.toBeInTheDocument()
    expect(router.state.location.search).toBe('?status=REJECTED')

    await click('Accepted · 0')
    expect(await screen.findByText('You have no accepted offers')).toBeInTheDocument()

    await click('Pending · 1')
    expect(await card()).toBeInTheDocument()
    expect(router.state.location.search).toBe('')
  })

  it('opens the status and the page of the address, and pending for a wrong one', async () => {
    offers = Array.from({ length: 21 }, (_, i) => ({ ...offer, id: i + 1, status: 'EXPIRED' }))
    openPage('/market/offers?status=EXPIRED&page=2')
    expect(await screen.findByText('Page 2 of 2')).toBeInTheDocument()
    expect(asked).toEqual(['status=EXPIRED&page=1'])

    asked = []
    openPage('/market/offers?status=OPEN&page=x')
    await waitFor(() => expect(asked).toEqual(['status=PENDING&page=0']))
  })

  it('goes from page to page, and another status starts at its first page', async () => {
    offers = Array.from({ length: 21 }, (_, i) => ({ ...offer, id: i + 1 }))
    const router = openPage()
    expect(await screen.findAllByRole('listitem')).toHaveLength(20)

    await click('Next')
    expect(await screen.findByText('Page 2 of 2')).toBeInTheDocument()
    expect(screen.getAllByRole('listitem')).toHaveLength(1)
    expect(router.state.location.search).toBe('?page=2')

    await click('Expired · 0')
    expect(router.state.location.search).toBe('?status=EXPIRED')
  })

  it('leads back from a page that is not there any more', async () => {
    openPage('/market/offers?page=5')
    await click('Go to the first page')
    expect(await card()).toBeInTheDocument()
  })

  it('says when an offer ends soon', async () => {
    offers = [{ ...offer, endsSoon: true }]
    openPage()
    expect(await screen.findByText('Ends soon')).toBeInTheDocument()
  })
})

describe('what a buyer can do with an offer (ATC-073)', () => {
  it('leads to the listing to change a pending offer', async () => {
    openPage()
    expect(await screen.findByRole('link', { name: 'Change offer: Test beans' })).toHaveAttribute(
      'href',
      '/market/listings/7',
    )
  })

  it('can only withdraw when the listing is not for sale', async () => {
    offers = [{ ...offer, listingForSale: false }]
    openPage()

    expect(await screen.findByText(/You can still withdraw it/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Withdraw offer: Test beans' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Test beans/ })).not.toBeInTheDocument()
  })

  it('says that an accepted offer goes on as an order', async () => {
    offers = [{ ...offer, status: 'ACCEPTED' }]
    openPage('/market/offers?status=ACCEPTED')

    expect(await screen.findByText(/^The farmer accepted your offer/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'See the listing: Test beans' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^Withdraw offer/ })).not.toBeInTheDocument()
    expect(screen.queryByText('Open until')).not.toBeInTheDocument()
  })

  it.each([
    ['REJECTED', 'The farmer did not accept this offer.'],
    ['EXPIRED', 'The time of this offer ended before the farmer answered.'],
    ['WITHDRAWN', 'You took this offer back.'],
  ] as const)('can make a new offer after one that is %s', async (status, text) => {
    offers = [{ ...offer, status, canOfferAgain: true }]
    openPage(`/market/offers?status=${status}`)

    expect(await screen.findByText(text)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Make a new offer: Test beans' })).toHaveAttribute(
      'href',
      '/market/listings/7',
    )
    expect(screen.queryByRole('button', { name: /^Withdraw offer/ })).not.toBeInTheDocument()
  })

  it('shows no link when a closed offer is on a listing that is not for sale', async () => {
    offers = [{ ...offer, status: 'REJECTED', listingForSale: false }]
    openPage('/market/offers?status=REJECTED')

    expect(await screen.findByText('This produce is not for sale now.')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Test beans/ })).not.toBeInTheDocument()
  })
})

describe('withdraw from my offers (ATC-073)', () => {
  it('asks first, then moves the offer to Withdrawn', async () => {
    openPage()
    await click('Withdraw offer: Test beans')
    expect(screen.getByText(/cannot accept a withdrawn offer/)).toBeInTheDocument()
    expect(sent).toEqual([])

    await click('Yes, withdraw')
    const message = await screen.findByText(/^Your offer was withdrawn/)
    expect(sent).toEqual(['/api/marketplace/offers/3/withdraw'])
    expect(message.closest('[tabindex="-1"]')).toHaveFocus()
    expect(await screen.findByRole('button', { name: 'Withdrawn · 1' })).toBeInTheDocument()
    expect(screen.getByText('You have no pending offers')).toBeInTheDocument()

    await click('Withdrawn · 1')
    expect(await card()).toBeInTheDocument()
    expect(screen.queryByText(/^Your offer was withdrawn/)).not.toBeInTheDocument()
  })

  it('takes the offer out at once, also when the list loads slowly', async () => {
    openPage()
    await card()
    let reload: (answer: Response) => void = () => undefined
    listAnswer = () => new Promise<Response>((resolve) => (reload = resolve))
    await click('Withdraw offer: Test beans')
    await click('Yes, withdraw')

    expect(await screen.findByText(/^Your offer was withdrawn/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Yes, withdraw' })).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Test beans' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Withdrawn · 1' })).toBeInTheDocument()
    expect(sent).toEqual(['/api/marketplace/offers/3/withdraw'])
    act(() => reload(list(new URLSearchParams('status=PENDING&page=0'))))
  })

  it('takes the offer out also when the list cannot load again', async () => {
    openPage()
    await card()
    listAnswer = () => json(500, { status: 500 })
    await click('Withdraw offer: Test beans')
    await click('Yes, withdraw')

    expect(await screen.findByText(/^Your offer was withdrawn/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Yes, withdraw' })).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Test beans' })).not.toBeInTheDocument()
    expect(sent).toEqual(['/api/marketplace/offers/3/withdraw'])
  })

  it('keeps the offer when the buyer changes their mind', async () => {
    openPage()
    await click('Withdraw offer: Test beans')
    await click('Keep my offer')

    expect(sent).toEqual([])
    expect(screen.getByRole('button', { name: 'Withdraw offer: Test beans' })).toHaveFocus()
  })

  it('says when the farmer answered first, and shows the new status', async () => {
    withdrawAnswer = () => {
      offers = [{ ...offer, status: 'ACCEPTED' }]
      return json(409, { status: 409, code: 'OFFER_CLOSED' })
    }
    openPage()
    await click('Withdraw offer: Test beans')
    await click('Yes, withdraw')

    expect(await screen.findByText(/^This offer is not open any more/)).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Accepted · 1' })).toBeInTheDocument()
  })

  it('says when it failed without internet, and the offer stays', async () => {
    openPage()
    await click('Withdraw offer: Test beans')
    withdrawAnswer = () => {
      throw new TypeError('Failed to fetch')
    }
    act(() => onlineManager.setOnline(false))
    await click('Yes, withdraw')

    expect(await screen.findByText(/^Your offer could not be withdrawn/)).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Test beans' })).toBeInTheDocument()
  })
})

describe('my offers without a list (ATC-073)', () => {
  it('leads a buyer without offers to the market', async () => {
    offers = []
    openPage()

    expect(await screen.findByText('No offers yet')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Find produce in Market' })).toHaveAttribute(
      'href',
      '/market',
    )
    expect(screen.queryByRole('group')).not.toBeInTheDocument()
  })

  it.each([401, 403])('asks for a buyer account (%i)', async (status) => {
    listAnswer = () => json(status, { status })
    openPage()
    expect(await screen.findByRole('alert')).toHaveTextContent('Sign in as a buyer')
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
  })

  it('says when the offers could not be loaded, and can try again', async () => {
    listAnswer = () => json(500, { status: 500 })
    openPage()
    expect(await screen.findByRole('alert')).toHaveTextContent('Your offers could not be loaded')

    listAnswer = undefined
    await click('Try again')
    expect(await card()).toBeInTheDocument()
  })

  it('keeps the offers when only a reload fails, and says that they may be old', async () => {
    openPage()
    await click('Withdraw offer: Test beans')
    withdrawAnswer = () => json(500, { status: 500 })
    listAnswer = () => json(500, { status: 500 })
    await click('Yes, withdraw')

    expect(await screen.findByText(/This list may be old/)).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Test beans' })).toBeInTheDocument()
  })
})
