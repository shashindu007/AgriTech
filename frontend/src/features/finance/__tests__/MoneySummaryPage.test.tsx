import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import { useSessionStore } from '../../../stores/session'
import { accessibilityProblems } from '../../../test/axe'
import type { CycleCosts, MoneySummary } from '../api/queries'
import { MoneySummaryPage } from '../pages/MoneySummaryPage'

// Made-up crops and money only (docs/rules/README.md)
const beans = { nameEn: 'Test Beans', nameSi: 'බෝංචි', nameTa: '' }
const cycles: CycleCosts[] = [
  { cropCycleId: 21, crop: beans, plotName: 'North Field', plantingDate: '2026-10-01' },
]
const autumn: MoneySummary = {
  from: '2026-10-01',
  to: '2026-12-29',
  costTotalLkr: 1350.75,
  costCount: 4,
  costs: [
    { category: 'LABOUR', amountLkr: 1050.25 },
    { category: 'SEED', amountLkr: 300.5 },
  ],
  incomeTotalLkr: 5300,
  incomeCount: 1,
  income: [{ source: 'SALE', amountLkr: 5300 }],
  resultLkr: 3949.25,
  crops: [
    {
      cropCycleId: 21,
      crop: beans,
      plotName: 'North Field',
      plotRemoved: false,
      plantingDate: '2026-10-01',
      costLkr: 1350.75,
      incomeLkr: 5000,
      resultLkr: 3649.25,
    },
    { cropCycleId: null, costLkr: 0, incomeLkr: 300, resultLkr: null, plotRemoved: false },
  ],
}

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
  })
}

/** What the server answers next, and what it was asked */
let summary: () => Response
let crops: () => Response
let asked: string[]

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-12-29T06:00:00Z') })
  summary = () => json(200, autumn)
  crops = () => json(200, cycles)
  asked = []
  vi.stubGlobal('fetch', async (path: string) => {
    if (path === '/api/finance/cycles') return crops()
    asked.push(path.replace('/api/finance/summary?', ''))
    return summary()
  })
  vi.stubGlobal('print', vi.fn())
  useSessionStore.setState({ user: { id: 1, fullName: 'Test Farmer', roles: ['FARMER'] } })
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
  usePreferencesStore.setState({ language: 'en' })
  useSessionStore.getState().clear()
})

function renderAt(address = '/farm/summary') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: '/farm/summary', element: <MoneySummaryPage /> }], {
    initialEntries: [address],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

const setDay = (label: string, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } })

describe('My money summary (ATC-030)', () => {
  it('starts with the last three months and shows costs, income and the result', async () => {
    renderAt()

    expect(
      await screen.findByRole('heading', { name: '1 Oct 2026 to 29 Dec 2026' }),
    ).toBeInTheDocument()
    expect(asked).toEqual(['from=2026-10-01&to=2026-12-29'])
    expect(screen.getByText('4 costs saved')).toBeInTheDocument()
    expect(screen.getByText('1 income saved')).toBeInTheDocument()
    expect(screen.getByText('Rs 3,949.25 more than you spent')).toBeInTheDocument()
    const kinds = screen.getByRole('list', { name: 'Costs by kind' })
    expect(within(kinds).getAllByRole('listitem')[0]).toHaveTextContent('LabourRs 1,050.25')
    const byCrop = screen.getByRole('table', { name: 'Each crop' })
    const [, first, last] = within(byCrop).getAllByRole('row')
    expect(first).toHaveTextContent('Test BeansOn North Field · Planted 1 Oct 2026')
    expect(first).toHaveTextContent('Rs 3,649.25 more')
    expect(last).toHaveTextContent('Income without a crop')
    expect(last).toHaveTextContent('Not known')
    expect(await accessibilityProblems()).toEqual([])
  })

  it('opens the print window, and the paper says whose records these are', async () => {
    renderAt('/farm/summary?crop=21')

    await userEvent.click(await screen.findByRole('button', { name: 'Print or save as PDF' }))

    expect(window.print).toHaveBeenCalledOnce()
    expect(screen.getByText('Farmer: Test Farmer')).toBeInTheDocument()
    expect(screen.getByText('Test Beans on North Field')).toBeInTheDocument()
    expect(screen.getByText('Printed on 29 Dec 2026')).toBeInTheDocument()
    expect(screen.getByText(/It is not an official document/)).toBeInTheDocument()
  })

  it('changes the days with one tap and keeps them in the address', async () => {
    const router = renderAt()
    await screen.findByRole('table', { name: 'Each crop' })
    expect(screen.getByRole('button', { name: 'Last 3 months' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )

    await userEvent.click(screen.getByRole('button', { name: 'This year' }))

    expect(asked.at(-1)).toBe('from=2026-01-01&to=2026-12-29')
    expect(router.state.location.search).toBe('?from=2026-01-01&to=2026-12-29')
    expect(screen.getByLabelText('First day')).toHaveValue('2026-01-01')
  })

  it('takes own dates, and asks nothing while they are wrong', async () => {
    renderAt()
    await screen.findByRole('table', { name: 'Each crop' })

    setDay('Last day', '2026-09-01')

    expect(screen.getByText('The last day cannot be before the first day.')).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
    expect(asked).toHaveLength(1)

    setDay('First day', '2026-08-01')
    expect(await screen.findByRole('table', { name: 'Each crop' })).toBeInTheDocument()
    expect(asked.at(-1)).toBe('from=2026-08-01&to=2026-09-01')

    setDay('First day', '')
    expect(screen.getByText('Choose a date.')).toBeInTheDocument()
  })

  it('shows one crop', async () => {
    renderAt()
    await screen.findByRole('option', { name: /Test Beans/ })

    await userEvent.selectOptions(screen.getByLabelText('Crop'), '21')

    expect(asked.at(-1)).toBe('from=2026-10-01&to=2026-12-29&cropCycleId=21')
  })

  it('says that nothing is saved, without a print button', async () => {
    summary = () => json(200, { ...autumn, costCount: 0, incomeCount: 0, crops: [] })
    renderAt()

    expect(await screen.findByText('Nothing saved for these days')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Print/ })).not.toBeInTheDocument()
  })

  it.each([
    [{ resultLkr: null, incomeCount: 0, income: [] }, /There is no result until both/],
    [{ resultLkr: -200 }, 'Rs 200 less than you spent'],
    [{ resultLkr: 0 }, 'The same as you spent'],
  ])('puts the result in words', async (change, text) => {
    summary = () => json(200, { ...autumn, ...change })
    renderAt()

    expect(await screen.findByText(text)).toBeInTheDocument()
  })

  it('tries again when the summary could not be loaded', async () => {
    summary = () => json(500, { status: 500 })
    renderAt()
    expect(await screen.findByText('Your summary could not be loaded')).toBeInTheDocument()

    summary = () => json(200, autumn)
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByRole('table', { name: 'Each crop' })).toBeInTheDocument()
  })

  it('offers all crops when the crop in the address is not found', async () => {
    summary = () => json(404, { status: 404 })
    renderAt('/farm/summary?crop=99')
    expect(await screen.findByText('This crop was not found')).toBeInTheDocument()

    summary = () => json(200, autumn)
    await userEvent.click(screen.getByRole('button', { name: 'Show all crops' }))

    expect(await screen.findByRole('table', { name: 'Each crop' })).toBeInTheDocument()
    expect(asked.at(-1)).toBe('from=2026-10-01&to=2026-12-29')
  })

  it('still works without the list of crops', async () => {
    crops = () => json(500, { status: 500 })
    renderAt()
    expect(await screen.findByText(/Your crops could not be loaded/)).toBeInTheDocument()
    expect(await screen.findByRole('table', { name: 'Each crop' })).toBeInTheDocument()
  })

  it('refuses another role', async () => {
    summary = () => json(403, { status: 403 })
    renderAt()

    expect(await screen.findByText('Only farmers can see a money summary.')).toBeInTheDocument()
  })

  it('speaks Sinhala', async () => {
    usePreferencesStore.setState({ language: 'si' })
    renderAt()

    expect(await screen.findByRole('heading', { name: 'මගේ මුදල් සාරාංශය' })).toBeInTheDocument()
    expect(await screen.findByText('බෝංචි')).toBeInTheDocument()
  })
})
