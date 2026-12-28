import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { HandledAction, ReportCase } from '../api/moderationQueries'
import { ReportsPage } from '../pages/ReportsPage'
import { accessibilityProblems } from '../../../test/axe'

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
  listings: [{ listing, canHide: true, canRemove: true }],
  own: false,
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
    expect(await accessibilityProblems()).toEqual([])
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
        body: { decision: 'HIDE_LISTING', listingId: 30, reason: 'Not real' },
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
        body: { decision: 'REMOVE_LISTING', listingId: 30, reason: 'Not real' },
      },
    ])
  })

  it('hides the chosen one of two listings and keeps the other report', async () => {
    const carrots = { ...listing, id: 31, crop: { nameEn: 'Test Carrots' } }
    const [newest, older] = reported.reports ?? []
    const seller: ReportCase = {
      ...reported,
      targetType: 'USER',
      reports: [
        { ...newest, listingId: 31 },
        { ...older, listingId: 30 },
      ],
      listings: [
        { listing: carrots, canHide: true, canRemove: true },
        { listing, canHide: true, canRemove: true },
      ],
    }
    answers[`${PATH}/cases?page=0`] = () => json(200, pageOf([seller]))
    answers[`${PATH}/reports/7/decision`] = () => {
      answers[`${PATH}/cases?page=0`] = () =>
        json(
          200,
          pageOf([
            {
              ...seller,
              reportCount: 1,
              reports: seller.reports?.slice(0, 1),
              listings: seller.listings?.slice(0, 1),
            },
          ]),
        )
      return new Response(null, { status: 204 })
    }
    renderPage()
    await results()

    const reports = within(screen.getByRole('list', { name: 'What was reported' }))
    const [first, second] = reports.getAllByRole('listitem')
    expect(first).toHaveTextContent('Listing 1')
    expect(second).toHaveTextContent('Listing 2')

    const beans = within(screen.getByRole('group', { name: 'Listing 2' }))
    expect(beans.getByText('Test Beans (Test District)')).toBeInTheDocument()
    await userEvent.click(beans.getByRole('button', { name: 'Hide the listing' }))
    expect(beans.getByText(/Only the reports about this listing/)).toBeInTheDocument()
    await userEvent.type(beans.getByLabelText('Reason'), 'Not real')
    await userEvent.click(beans.getByRole('button', { name: 'Yes, hide it' }))

    expect(await screen.findByText('The listing is hidden.')).toBeInTheDocument()
    expect(posts).toEqual([
      {
        path: `${PATH}/reports/7/decision`,
        body: { decision: 'HIDE_LISTING', listingId: 30, reason: 'Not real' },
      },
    ])
    // The report from the other listing still waits, ready for the next decision
    expect(await screen.findByRole('button', { name: 'Hide the listing' })).toBeInTheDocument()
    expect(screen.queryByText('Test Beans (Test District)')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Reason')).not.toBeInTheDocument()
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
          {
            ...reported,
            listings: [{ listing, canHide: false, canRemove: false }],
            canSuspend: false,
          },
        ]),
      )
    renderPage()
    await results()

    expect(screen.getByRole('button', { name: 'Warn the user' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Hide the listing' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Already handled' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Remove the listing' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Suspend the account' })).not.toBeInTheDocument()
  })

  it('closes the reports about a listing that is removed already', async () => {
    const removed = { ...listing, status: 'REMOVED' }
    answers[`${PATH}/cases?page=0`] = () =>
      json(
        200,
        pageOf([
          {
            ...reported,
            listings: [
              { listing: removed, canHide: false, canRemove: false, alreadyHandled: true },
            ],
          },
        ]),
      )
    renderPage()
    await results()

    await click('Already handled')
    expect(screen.getByText('Only administrators read this.')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Reason'), 'Removed before')
    await click('Close the reports')

    expect(await screen.findByText('The reports are closed.')).toBeInTheDocument()
    expect(posts).toEqual([
      {
        path: `${PATH}/reports/7/decision`,
        body: { decision: 'ALREADY_HANDLED', listingId: 30, reason: 'Removed before' },
      },
    ])
  })

  it('has no buttons on a report about me', async () => {
    answers[`${PATH}/cases?page=0`] = () =>
      json(
        200,
        pageOf([
          { ...reported, listings: [{ listing, canHide: false, canRemove: false }], own: true },
        ]),
      )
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
