import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { HandledAction, ReportCase } from '../api/moderationQueries'
import { ReportsPage } from '../pages/ReportsPage'

// Made-up people and produce
const listing = {
  id: 30,
  crop: { nameEn: 'Test Beans' },
  district: { nameEn: 'Test District' },
  quantityAvailable: 60,
  unit: { nameEn: 'Kilogram' },
  status: 'ACTIVE',
}
const reported: ReportCase = {
  reportId: 7,
  targetType: 'LISTING',
  firstReportedAt: '2026-12-22T03:40:00Z',
  reportCount: 2,
  reports: [
    {
      id: 7,
      reason: 'FAKE',
      details: 'The photo is not real.',
      reporterName: 'Test Buyer',
      createdAt: '2026-12-23T03:40:00Z',
    },
    { id: 5, reason: 'MISLEADING', reporterName: 'Test Trader', createdAt: '2026-12-22T03:40:00Z' },
  ],
  user: { id: 2, fullName: 'Test Farmer', roles: ['FARMER'], warnings: 1, openOrders: 3 },
  listing,
  own: false,
  canHideListing: true,
  canRemoveListing: true,
  canSuspend: true,
}
const hiding: HandledAction = {
  id: 90,
  action: 'HIDE',
  targetType: 'LISTING',
  adminName: 'Test Admin',
  reason: 'Not real',
  createdAt: '2026-12-24T03:40:00Z',
  reportCount: 2,
  userName: 'Test Farmer',
  listing: { ...listing, status: 'HIDDEN' },
  canShowAgain: true,
}

const PATH = '/api/admin/moderation'
const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })
const pageOf = (items: unknown[]) => ({ items, totalPages: items.length ? 1 : 0 })

let answers: Record<string, () => Response>
let posts: { path: string; body: unknown }[]

beforeEach(() => {
  posts = []
  answers = {
    [`${PATH}/counts`]: () => json(200, { openCases: 1 }),
    [`${PATH}/cases?page=0`]: () => json(200, pageOf([reported])),
    [`${PATH}/actions?page=0`]: () => json(200, pageOf([hiding])),
    [`${PATH}/suspended-users?page=0`]: () =>
      json(
        200,
        pageOf([{ user: reported.user, reason: 'Fraud', suspendedAt: '2026-12-24T03:40:00Z' }]),
      ),
  }
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    if (init?.method === 'POST') {
      posts.push({ path, body: JSON.parse(String(init.body)) })
      return answers[path]?.() ?? new Response(null, { status: 204 })
    }
    return answers[path]?.() ?? json(404, { status: 404 })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function renderPage(address = '/admin/reports') {
  render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <MemoryRouter initialEntries={[address]}>
        <ReportsPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const results = () => screen.findByRole('list', { name: 'Results' })
const click = (name: string) => userEvent.click(screen.getByRole('button', { name }))

describe('ReportsPage', () => {
  it('shows a case with the reasons and what is known about the listing and the user', async () => {
    renderPage()

    const list = await results()
    expect(within(list).getByText('Test Beans')).toBeInTheDocument()
    expect(within(list).getByText('Fake listing or seller')).toBeInTheDocument()
    expect(within(list).getByText('The photo is not real.')).toBeInTheDocument()
    expect(within(list).getByText('Wrong or misleading information')).toBeInTheDocument()
    expect(within(list).getByText('Test Farmer')).toBeInTheDocument()
    expect(list).toHaveTextContent('2 reports')
    expect(await screen.findByRole('button', { name: 'Waiting (1)' })).toBeInTheDocument()
  })

  it('hides a listing only with a reason', async () => {
    renderPage()
    await results()

    await click('Hide the listing')
    await click('Yes, hide it')
    expect(await screen.findByText('Write the reason.')).toBeInTheDocument()
    expect(posts).toHaveLength(0)

    await userEvent.type(screen.getByLabelText('Reason'), 'Not real')
    await click('Yes, hide it')

    expect(await screen.findByText('The listing is hidden.')).toBeInTheDocument()
    expect(posts).toEqual([
      {
        path: `${PATH}/reports/7/decision`,
        body: { decision: 'HIDE_LISTING', reason: 'Not real' },
      },
    ])
  })

  it('says that a removal is for good before it is sent', async () => {
    renderPage()
    await results()

    await click('Remove the listing')
    expect(screen.getByText(/cannot be undone/)).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Reason'), 'Not real')
    await click('Yes, remove it')

    expect(await screen.findByText('The listing is removed.')).toBeInTheDocument()
    expect(posts).toEqual([
      {
        path: `${PATH}/reports/7/decision`,
        body: { decision: 'REMOVE_LISTING', reason: 'Not real' },
      },
    ])
  })

  it('warns about open orders before suspending', async () => {
    renderPage()
    await results()

    await click('Suspend the account')

    expect(screen.getByText(/3 orders that are not finished/)).toBeInTheDocument()
    expect(screen.getByText(/signed out and cannot sign in/)).toBeInTheDocument()
  })

  it('offers only what is possible', async () => {
    answers[`${PATH}/cases?page=0`] = () =>
      json(
        200,
        pageOf([
          { ...reported, canHideListing: false, canRemoveListing: false, canSuspend: false },
        ]),
      )
    renderPage()
    await results()

    expect(screen.getByRole('button', { name: 'Warn the user' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Hide the listing' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Remove the listing' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Suspend the account' })).not.toBeInTheDocument()
  })

  it('has no buttons on a report about me', async () => {
    answers[`${PATH}/cases?page=0`] = () => json(200, pageOf([{ ...reported, own: true }]))
    renderPage()

    expect(await results()).toHaveTextContent('This report is about you')
    expect(screen.queryByRole('button', { name: 'Nothing wrong' })).not.toBeInTheDocument()
  })

  it('says when another administrator was faster', async () => {
    answers[`${PATH}/reports/7/decision`] = () => json(409, { status: 409 })
    renderPage()
    await results()

    await click('Nothing wrong')
    await userEvent.type(screen.getByLabelText('Reason'), 'Fine')
    await click('Close the reports')

    expect(await screen.findByText(/handled already or changed/)).toBeInTheDocument()
  })

  it('shows a hidden listing again', async () => {
    renderPage('/admin/reports?tab=HANDLED')
    expect(await results()).toHaveTextContent('Reason: Not real')

    await click('Show again')
    await userEvent.type(screen.getByLabelText('Reason'), 'Photo is fixed')
    await click('Yes, show again')

    expect(await screen.findByText('The listing is not hidden any more.')).toBeInTheDocument()
    expect(posts).toEqual([
      { path: `${PATH}/listings/30/show-again`, body: { reason: 'Photo is fixed' } },
    ])
  })

  it('lifts a suspension', async () => {
    renderPage()
    await results()
    await click('Suspended accounts')
    expect(await results()).toHaveTextContent('Reason: Fraud')

    await click('Lift the suspension')
    await userEvent.type(screen.getByLabelText('Reason'), 'Explained')
    await click('Yes, lift it')

    expect(await screen.findByText('The user can sign in again.')).toBeInTheDocument()
    expect(posts).toEqual([
      { path: `${PATH}/users/2/lift-suspension`, body: { reason: 'Explained' } },
    ])
  })

  it('goes to the last page when the page in the address is gone', async () => {
    answers[`${PATH}/cases?page=2`] = () => json(200, { items: [], totalPages: 1 })
    renderPage('/admin/reports?page=3')

    expect(within(await results()).getByText('Test Beans')).toBeInTheDocument()
  })
})
