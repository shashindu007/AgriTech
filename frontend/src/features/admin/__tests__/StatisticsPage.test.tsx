import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import i18n from '../../../i18n'
import { accessibilityProblems } from '../../../test/axe'
import type { Statistics } from '../api/statisticsQueries'
import { DayTooltip } from '../components/OrdersPerDayChart'
import { StatisticsPage } from '../pages/StatisticsPage'

// Made-up totals
const month: Statistics = {
  readAt: '2026-12-24T04:00:00Z',
  now: {
    accounts: {
      total: 1284,
      byRole: { FARMER: 900, BUYER: 400, DEALER: 12, OFFICER: 5, ADMIN: 2 },
    },
    growingCrops: 640,
    listings: 75,
    openOrders: 8,
    openOrdersValue: 52500.5,
    weatherAlerts: 3,
  },
  period: {
    from: '2026-12-22',
    to: '2026-12-24',
    newOrders: 6,
    completedOrders: 4,
    completedValue: 31000,
    cancelledOrders: 1,
    newOrdersPerDay: [
      { day: '2026-12-22', orders: 5 },
      { day: '2026-12-23', orders: 0 },
      { day: '2026-12-24', orders: 1 },
    ],
  },
}
const quietWeek: Statistics = {
  ...month,
  period: {
    from: '2026-12-18',
    to: '2026-12-24',
    newOrders: 0,
    completedOrders: 0,
    completedValue: 0,
    cancelledOrders: 0,
    newOrdersPerDay: [{ day: '2026-12-24', orders: 0 }],
  },
}

let answers: Record<string, () => Response>
let requests: string[]

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

beforeEach(() => {
  requests = []
  answers = {
    '/api/admin/statistics?days=30': () => json(200, month),
    '/api/admin/statistics?days=7': () => json(200, quietWeek),
  }
  vi.stubGlobal('fetch', async (path: string) => {
    requests.push(path)
    return answers[path]?.() ?? json(400, { status: 400 })
  })
  // Thu 24 Dec, 10:00 in Sri Lanka. Only Date is faked, so timers still run.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-24T04:30:00Z'))
})

afterEach(async () => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
  await i18n.changeLanguage('en')
})

function renderPage(path = '/admin/statistics') {
  return render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <MemoryRouter initialEntries={[path]}>
        <StatisticsPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

/** The value beside this label */
const valueOf = async (label: string) =>
  (await screen.findByText(label, { selector: 'dt' })).nextElementSibling?.textContent

describe('Platform statistics (ATC-096)', () => {
  it('shows the totals of now, and when they were counted', async () => {
    renderPage()

    expect(await valueOf('Accounts')).toBe('1,284')
    expect(await valueOf('Growing crops')).toBe('640')
    expect(await valueOf('Listings for sale')).toBe('75')
    expect(await valueOf('Weather alerts')).toBe('3')
    expect(await valueOf('Farmer')).toBe('900')
    expect(screen.getByText('Counted Thu 24 Dec, 9:30 am')).toBeInTheDocument()
    expect(requests).toEqual(['/api/admin/statistics?days=30'])
  })

  it('keeps agreed and completed values apart', async () => {
    renderPage()

    expect(await valueOf('Value of open orders')).toBe('Rs 52,500.50')
    expect(screen.getByText(/These sales are not completed/)).toBeInTheDocument()
    expect(await valueOf('Value of completed orders')).toBe('Rs 31,000')
  })

  it('draws the orders of each day and gives the same numbers as a table', async () => {
    renderPage()

    expect(
      await screen.findByRole('img', {
        name: '6 new orders from Tue 22 Dec to Thu 24 Dec, one bar for each day',
      }),
    ).toBeInTheDocument()
    await userEvent.click(screen.getByText('Show the numbers as a table'))
    const rows = within(screen.getByRole('table')).getAllByRole('row').slice(1)
    expect(rows.map((row) => row.textContent)).toEqual([
      'Thu 24 Dec1',
      'Wed 23 Dec0',
      'Tue 22 Dec5',
    ])
  })

  it('shows another period, and says so when nothing was ordered', async () => {
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Last 7 days' }))

    expect(await screen.findByText('There were no new orders in these days.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Last 7 days' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
    expect(screen.getByText('Fri 18 Dec to Thu 24 Dec')).toBeInTheDocument()
    expect(requests).toContain('/api/admin/statistics?days=7')
  })

  it('opens with the period of the address, and ignores one it does not know', async () => {
    renderPage('/admin/statistics?days=7')
    expect(await screen.findByText('There were no new orders in these days.')).toBeInTheDocument()
    expect(requests).toEqual(['/api/admin/statistics?days=7'])

    requests = []
    renderPage('/admin/statistics?days=9999')
    await screen.findByRole('img')
    expect(requests).toEqual(['/api/admin/statistics?days=30'])
  })

  it('counts again when asked', async () => {
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Count again' }))

    expect(requests).toHaveLength(2)
  })

  it('keeps the old numbers when the new ones cannot be loaded', async () => {
    renderPage()
    await valueOf('Accounts')
    answers['/api/admin/statistics?days=30'] = () => json(500, { status: 500 })

    await userEvent.click(screen.getByRole('button', { name: 'Count again' }))

    expect(await screen.findByText(/newest numbers could not be loaded/)).toBeInTheDocument()
    expect(await valueOf('Accounts')).toBe('1,284')
  })

  it('explains that only administrators can see it', async () => {
    answers['/api/admin/statistics?days=30'] = () => json(403, { status: 403 })
    renderPage()

    expect(
      await screen.findByText('Only administrators can see the statistics'),
    ).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Count again' })).not.toBeInTheDocument()
  })

  it('works in Sinhala', async () => {
    await i18n.changeLanguage('si')
    renderPage()

    expect(await valueOf('වැවෙන බෝග')).toBe('640')
  })

  it('has no accessibility problems', async () => {
    const { container } = renderPage()
    await screen.findByRole('img')

    expect(await accessibilityProblems(container)).toEqual([])
  })

  it('names the day and the orders under the finger or mouse', () => {
    const payload = [{ payload: { day: '2026-12-22', orders: 1 } }]
    const { rerender, container } = render(<DayTooltip active payload={payload} />)

    expect(screen.getByText('Tue 22 Dec')).toBeInTheDocument()
    expect(screen.getByText('1 new order')).toBeInTheDocument()

    rerender(<DayTooltip active={false} payload={payload} />)
    expect(container).toBeEmptyDOMElement()
  })
})
