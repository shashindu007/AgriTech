import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { AuditLogEntry, AuditLogPage as Page } from '../api/auditQueries'
import { AuditLogPage } from '../pages/AuditLogPage'

// Made-up changes
const roles: AuditLogEntry = {
  id: 12,
  actorId: 3,
  actorName: 'Test Admin',
  action: 'USER_ROLES_CHANGED',
  entity: 'users',
  entityId: 40,
  reason: 'Asked for a buyer account',
  before: { roles: ['FARMER'] },
  after: { roles: ['FARMER', 'BUYER'] },
  createdAt: '2026-12-23T03:40:00Z',
}
const plot: AuditLogEntry = {
  id: 11,
  actorId: null,
  actorName: null,
  action: 'PLOT_ARCHIVED',
  entity: 'plots',
  entityId: 7,
  reason: null,
  before: null,
  after: null,
  createdAt: '2026-12-22T03:40:00Z',
}
const pageOf = (items: AuditLogEntry[], page = 0, totalItems = items.length): Page => ({
  items,
  page,
  size: 20,
  totalItems,
  totalPages: Math.ceil(totalItems / 20),
})

let answers: Record<string, () => Response>
let requests: string[]

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

beforeEach(() => {
  requests = []
  answers = {
    '/api/admin/audit-logs?page=0': () => json(200, pageOf([roles, plot])),
    '/api/admin/audit-logs/filter-options': () =>
      json(200, { actions: ['PLOT_ARCHIVED', 'USER_ROLES_CHANGED'], entities: ['plots', 'users'] }),
  }
  vi.stubGlobal('scrollTo', vi.fn())
  vi.stubGlobal('fetch', async (path: string) => {
    requests.push(path)
    return answers[path]?.() ?? json(404, { status: 404 })
  })
  // Thu 24 Dec, 10:00 in Sri Lanka. Only Date is faked, so timers still run.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-24T04:30:00Z'))
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

function renderPage(path = '/admin/audit-logs') {
  render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <MemoryRouter initialEntries={[path]}>
        <AuditLogPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

/** The tile that has this text */
const rowOf = async (text: string) =>
  within((await screen.findByText(text)).closest('li') as HTMLElement)

describe('Audit history (ATC-097)', () => {
  it('shows who changed what, when, why, and the values before and after', async () => {
    renderPage()

    const row = await rowOf('users #40')
    expect(row.getByText('Roles changed')).toBeInTheDocument()
    expect(row.getByText(/By Test Admin \(user 3\) · Wed 23 Dec, 9:10 am/)).toBeInTheDocument()
    expect(row.getByText('Asked for a buyer account')).toBeInTheDocument()
    const values = within(row.getByRole('table'))
    expect(values.getByRole('rowheader', { name: 'roles' })).toBeInTheDocument()
    expect(values.getByText('["FARMER"]')).toBeInTheDocument()
    expect(values.getByText('["FARMER","BUYER"]')).toBeInTheDocument()

    const system = await rowOf('plots #7')
    expect(system.getByText(/By the system/)).toBeInTheDocument()
    expect(system.queryByRole('table')).not.toBeInTheDocument()
    expect(screen.getByText('2 changes found')).toBeInTheDocument()
  })

  it('leads from an offer or order to its whole history, and from nothing else', async () => {
    const order = { ...plot, id: 13, action: 'ORDER_CANCELLED', entity: 'orders', entityId: 5 }
    answers['/api/admin/audit-logs?page=0'] = () => json(200, pageOf([order, plot]))
    renderPage()

    const row = await rowOf('orders #5')
    expect(row.getByText('Order cancelled')).toBeInTheDocument()
    expect(row.getByRole('link', { name: 'See the whole offer and order' })).toHaveAttribute(
      'href',
      '/admin/trades?kind=orders&id=5',
    )
    expect((await rowOf('plots #7')).queryByRole('link')).not.toBeInTheDocument()
  })

  it('searches with the chosen filters and keeps them in the address', async () => {
    const query = 'action=USER_ROLES_CHANGED&actorId=3&from=2026-12-01&to=2026-12-23&page=0'
    answers[`/api/admin/audit-logs?${query}`] = () => json(200, pageOf([roles]))
    renderPage()

    await userEvent.selectOptions(
      await screen.findByRole('combobox', { name: 'What happened' }),
      await screen.findByRole('option', { name: 'Roles changed' }),
    )
    await userEvent.type(screen.getByLabelText(/User ID/), '3')
    await userEvent.type(screen.getByLabelText('From'), '2026-12-01')
    await userEvent.type(screen.getByLabelText('Until'), '2026-12-23')
    await userEvent.click(screen.getByRole('button', { name: 'Search' }))

    expect(await screen.findByText('1 change found')).toBeInTheDocument()
    expect(requests).toContain(`/api/admin/audit-logs?${query}`)
    expect(screen.queryByText('plots #7')).not.toBeInTheDocument()
  })

  it('reads the search from the address and moves to the next page', async () => {
    const first = 'entity=plots&page=0'
    const second = 'entity=plots&page=1'
    answers[`/api/admin/audit-logs?${first}`] = () => json(200, pageOf([plot], 0, 21))
    answers[`/api/admin/audit-logs?${second}`] = () => json(200, pageOf([plot], 1, 21))
    renderPage('/admin/audit-logs?entity=plots')

    expect(await screen.findByText('21 changes found')).toBeInTheDocument()
    expect(screen.getByRole('combobox', { name: 'Table' })).toHaveValue('plots')
    await userEvent.click(screen.getByRole('button', { name: 'Next' }))

    expect(await screen.findByText('Page 2 of 2')).toBeInTheDocument()
    expect(requests).toContain(`/api/admin/audit-logs?${second}`)
  })

  it('refuses a wrong ID or reversed days before asking the server', async () => {
    renderPage()
    await screen.findByText('users #40')

    await userEvent.type(screen.getByLabelText(/Record ID/), 'abc')
    await userEvent.type(screen.getByLabelText('From'), '2026-12-20')
    await userEvent.type(screen.getByLabelText('Until'), '2026-12-10')
    await userEvent.click(screen.getByRole('button', { name: 'Search' }))

    expect(
      await screen.findByText('Enter a whole number above 0, or leave it empty.'),
    ).toBeInTheDocument()
    expect(screen.getByText('Choose a last day on or after the first day.')).toBeInTheDocument()
    expect(requests.filter((path) => path.includes('entityId'))).toEqual([])
  })

  it('says so when nothing matches', async () => {
    answers['/api/admin/audit-logs?page=0'] = () => json(200, pageOf([]))
    renderPage()

    expect(await screen.findByText('No change matches this search.')).toBeInTheDocument()
  })

  it('tells everybody else that it is for administrators', async () => {
    for (const path of Object.keys(answers)) answers[path] = () => json(403, { status: 403 })
    renderPage()

    expect(
      await screen.findByText('Only administrators can see the audit history'),
    ).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Search' })).not.toBeInTheDocument()
  })
})
