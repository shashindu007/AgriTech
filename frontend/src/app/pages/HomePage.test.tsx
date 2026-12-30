import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore } from '../../stores/session'
import { routes } from '../router'

// The real Home page with its cards. All names, crops and amounts are made up.

const hours = (n: number) => new Date(Date.now() + n * 60 * 60 * 1000).toISOString()

const reminder = (id: number, title: string, dueAt: string) => ({
  id,
  title,
  reminderType: 'OTHER',
  status: 'OPEN',
  dueAt,
  plotName: 'Test plot',
})

const order = (id: number, crop: string, status: string) => ({
  id,
  status,
  side: 'FARMER',
  crop: { nameEn: crop },
})

const price = (id: number, crop: string, reportDate: string) => ({
  id,
  reportDate,
  crop: { nameEn: crop },
  market: { name: 'Test market' },
  unit: { code: 'KG' },
  priceAvgLkr: 100,
  source: { code: 'HARTI', updateFrequency: 'DAILY' },
})

const pageOf = <T,>(items: T[], more: Record<string, unknown> = {}) => ({
  items,
  page: 0,
  size: 20,
  totalItems: items.length,
  totalPages: 1,
  ...more,
})

type Answers = Record<string, { status?: number; body: unknown }>

let asked: string[]
let answers: Answers

beforeEach(() => {
  asked = []
  answers = {
    '/api/crops/reminders': { body: [] },
    '/api/weather/alerts': { body: [] },
    '/api/marketplace/orders': { body: pageOf([], { counts: [] }) },
    '/api/prices/market-prices': { body: pageOf([]) },
  }
  vi.stubGlobal('fetch', (address: string) => {
    const path = new URL(String(address), 'http://test').pathname
    asked.push(path)
    const { status = 200, body } = answers[path] ?? { body: pageOf([]) }
    return Promise.resolve(new Response(JSON.stringify(body), { status }))
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  useSessionStore.getState().clear()
})

function showHome(...roles: string[]) {
  useSessionStore.getState().signIn('token-1', { id: 1, fullName: 'Test Person', roles })
  return show()
}

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(routes, { initialEntries: ['/'] })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

/** The page itself, without the header and the menus */
const main = () => within(screen.getByRole('main'))

/** One card, found by its title */
const card = (title: string) =>
  within(main().getByRole('heading', { name: title }).closest('section') as HTMLElement)

const linkTo = (name: string) => main().getByRole('link', { name }).getAttribute('href')

const cardRequests = () =>
  asked.filter((path) => /^\/api\/(crops|weather|marketplace|prices)\//.test(path))

describe('Home page', () => {
  it('tells a visitor what the app does and asks nothing from the server', () => {
    useSessionStore.getState().clear()
    show()

    expect(main().getByRole('heading', { name: 'Farm and sell in one place' })).toBeInTheDocument()
    expect(linkTo('Register')).toBe('/register')
    expect(linkTo('Sign in')).toBe('/sign-in')
    expect(asked).toEqual([])
  })

  it('waits while it is not known who is signed in', () => {
    useSessionStore.setState({ status: 'checking', accessToken: null, user: null })
    show()

    expect(main().getByText('One moment…')).toBeInTheDocument()
    expect(main().queryByRole('link', { name: 'Register' })).not.toBeInTheDocument()
  })

  it('shows a farmer late and today’s work only, at most 3', async () => {
    answers['/api/crops/reminders'] = {
      body: [
        reminder(1, 'Late weeding', hours(-48)),
        reminder(2, 'Late watering', hours(-24)),
        reminder(3, 'Late planting', hours(-2)),
        reminder(4, 'Late spraying', hours(-1)),
        reminder(5, 'Next month work', hours(30 * 24)),
      ],
    }
    showHome('FARMER')

    const work = card('Work to do')
    expect(await work.findByText('Late weeding')).toBeInTheDocument()
    expect(work.getAllByRole('listitem')).toHaveLength(3)
    expect(work.getAllByText('Late')).toHaveLength(3)
    expect(work.queryByText('Next month work')).not.toBeInTheDocument()
    expect(work.getByRole('link', { name: 'All reminders' })).toHaveAttribute(
      'href',
      '/farm/reminders',
    )
  })

  it('says when there is no work for now', async () => {
    answers['/api/crops/reminders'] = { body: [reminder(5, 'Next month work', hours(30 * 24))] }
    showHome('FARMER')

    expect(
      await card('Work to do').findByText('No late work and nothing for today.'),
    ).toBeInTheDocument()
  })

  it('counts the orders in progress and leaves out finished ones', async () => {
    answers['/api/marketplace/orders'] = {
      body: pageOf(
        [
          order(9, 'Test beans', 'COMPLETED'),
          order(8, 'Test carrot', 'OFFER_ACCEPTED'),
          order(7, 'Test leeks', 'CANCELLED'),
        ],
        {
          counts: [
            { status: 'OFFER_ACCEPTED', count: 1 },
            { status: 'READY_FOR_COLLECTION', count: 2 },
            { status: 'COMPLETED', count: 5 },
            { status: 'CANCELLED', count: 4 },
          ],
        },
      ),
    }
    showHome('FARMER')

    const orders = card('Orders in progress')
    expect(await orders.findByText('In progress: 3')).toBeInTheDocument()
    expect(orders.getByRole('link', { name: 'See order: Test carrot' })).toHaveAttribute(
      'href',
      '/market/orders/8',
    )
    expect(orders.getAllByRole('listitem')).toHaveLength(1)
    expect(orders.getByRole('link', { name: 'All orders' })).toHaveAttribute(
      'href',
      '/market/orders',
    )
  })

  it('shows reference prices with source, report date and an old mark, at most 3', async () => {
    answers['/api/prices/market-prices'] = {
      body: pageOf([
        price(1, 'Test beans', '2020-01-15'),
        price(2, 'Test carrot', '2020-01-15'),
        price(3, 'Test leeks', '2020-01-15'),
        price(4, 'Test cabbage', '2020-01-15'),
      ]),
    }
    showHome('BUYER')

    const prices = card('Latest reference prices')
    expect(await prices.findByText('Test beans')).toBeInTheDocument()
    expect(prices.queryByText('Test cabbage')).not.toBeInTheDocument()
    expect(prices.getByText('Reference price')).toBeInTheDocument()
    expect(prices.getByText('Old price')).toBeInTheDocument()
    expect(prices.getByText(/HARTI · updated daily/)).toBeInTheDocument()
    expect(prices.getByRole('heading', { name: /15 Jan 2020/ })).toBeInTheDocument()
    expect(prices.getByRole('link', { name: 'All prices' })).toHaveAttribute('href', '/prices')
  })

  it('gives a farmer the farm cards and links', async () => {
    showHome('FARMER')

    expect(await main().findByRole('heading', { name: /weather alerts/i })).toBeInTheDocument()
    expect(linkTo('See the weather forecast')).toBe('/weather')
    expect(linkTo('Find farm supplies')).toBe('/supplies')
    expect(linkTo('See announcements')).toBe('/announcements')
    expect(main().queryByRole('link', { name: 'Search the market' })).not.toBeInTheDocument()
  })

  it('gives a buyer the market cards and asks only what a buyer may', async () => {
    showHome('BUYER')

    await card('Latest reference prices').findByText('No reference prices yet')
    await card('Orders in progress').findByText('No orders in progress.')
    expect(linkTo('Search the market')).toBe('/market')
    expect(linkTo('See my offers')).toBe('/market/offers')
    expect(main().queryByRole('heading', { name: 'Work to do' })).not.toBeInTheDocument()
    expect(cardRequests().sort()).toEqual(['/api/marketplace/orders', '/api/prices/market-prices'])
  })

  it('gives an officer the guidance and advice links', () => {
    showHome('OFFICER')

    expect(linkTo('Open the guidance')).toBe('/guidance')
    expect(linkTo('Open my advice')).toBe('/guidance/mine')
    expect(linkTo('See announcements')).toBe('/announcements')
    expect(cardRequests()).toEqual([])
  })

  it('gives an administrator the admin and weather links', () => {
    showHome('ADMIN')

    expect(linkTo('Open the admin pages')).toBe('/admin')
    expect(linkTo('Find farm supplies')).toBe('/supplies')
    expect(linkTo('See the weather forecast')).toBe('/weather')
    expect(cardRequests()).toEqual([])
  })

  it('gives a dealer the products and announcements', () => {
    showHome('DEALER')

    expect(linkTo('Open my products')).toBe('/my-products')
    expect(linkTo('See the orders')).toBe('/shop/orders')
    expect(linkTo('See announcements')).toBe('/announcements')
    expect(cardRequests()).toEqual([])
  })

  it('shows each card once to someone with two roles', () => {
    showHome('FARMER', 'BUYER')

    for (const title of ['Orders in progress', 'Latest reference prices', 'Work to do']) {
      expect(main().getAllByRole('heading', { name: title })).toHaveLength(1)
    }
    expect(linkTo('Search the market')).toBe('/market')
  })

  it('keeps the other cards when one cannot be loaded', async () => {
    answers['/api/marketplace/orders'] = { status: 500, body: {} }
    showHome('FARMER')

    expect(
      await card('Orders in progress').findByText('Your orders could not be loaded'),
    ).toBeInTheDocument()
    expect(
      card('Orders in progress').getByRole('button', { name: 'Try again' }),
    ).toBeInTheDocument()
    expect(await card('Work to do').findByText('No late work and nothing for today.')).toBeVisible()
    expect(
      await card('Latest reference prices').findByText('No reference prices yet'),
    ).toBeVisible()
  })
})
