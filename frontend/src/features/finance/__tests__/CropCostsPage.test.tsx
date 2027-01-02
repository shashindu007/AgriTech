import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import { accessibilityProblems } from '../../../test/axe'
import type { CycleCosts } from '../api/queries'
import { CropCostsPage } from '../pages/CropCostsPage'

// Made-up crops and costs only (docs/rules/README.md)
const beans: CycleCosts = {
  cropCycleId: 21,
  crop: { nameEn: 'Test Beans', nameSi: 'බෝංචි', nameTa: '' },
  plotId: 11,
  plotName: 'North Field',
  plotRemoved: false,
  status: 'ACTIVE',
  plantingDate: '2026-12-01',
  totalLkr: 6250,
  expenseCount: 4,
  categories: [
    { category: 'LABOUR', amountLkr: 4000 },
    { category: 'SEED', amountLkr: 2000 },
    { category: 'WATER', amountLkr: 250 },
  ],
  firstExpenseDate: '2026-12-02',
  lastExpenseDate: '2026-12-10',
  incomeTotalLkr: 9000,
  incomeCount: 2,
  resultLkr: 2750,
}

const oldChilli: CycleCosts = {
  cropCycleId: 7,
  crop: { nameEn: 'Test Chilli', nameSi: 'මිරිස්', nameTa: '' },
  plotId: 12,
  plotName: 'Old Field',
  plotRemoved: true,
  status: 'COMPLETED',
  plantingDate: '2026-05-01',
  totalLkr: 0,
  expenseCount: 0,
  categories: [],
}

function json(status: number, body?: unknown): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
  })
}

/** What the server answers next; a function so a test can change it before a retry */
let answer: () => Response

beforeEach(() => {
  // Dates show the year when it is not this year, so "today" is fixed
  vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-12-15T06:00:00Z') })
  answer = () => json(200, [beans, oldChilli])
  vi.stubGlobal('fetch', async (path: string) =>
    String(path) === '/api/finance/cycles' ? answer() : json(404, { status: 404 }),
  )
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
  usePreferencesStore.getState().setLanguage('en')
})

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: '/farm/costs', element: <CropCostsPage /> }], {
    initialEntries: ['/farm/costs'],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

function card(crop: string): HTMLElement {
  const section = screen.getByRole('heading', { name: crop }).closest('section')
  if (!section) throw new Error(`No card for ${crop}`)
  return section
}

describe('What my crops cost', () => {
  it('shows the total of each crop and its kinds of cost, the largest first', async () => {
    renderPage()

    expect(await screen.findByRole('heading', { name: 'Test Beans' })).toBeInTheDocument()
    const beansCard = card('Test Beans')
    expect(within(beansCard).getByText('Growing')).toBeInTheDocument()
    expect(within(beansCard).getByText('On North Field')).toBeInTheDocument()
    expect(within(beansCard).getByText('Rs 6,250')).toBeInTheDocument()
    expect(within(beansCard).getByText(/4 costs saved/)).toBeInTheDocument()

    const kinds = within(
      within(beansCard).getByRole('list', { name: 'Costs by kind' }),
    ).getAllByRole('listitem')
    expect(kinds.map((kind) => kind.textContent)).toEqual([
      'LabourRs 4,000 · 64% of the total',
      'SeedsRs 2,000 · 32% of the total',
      'WaterRs 250 · 4% of the total',
    ])
  })

  it('shows the income saved for each crop', async () => {
    renderPage()

    await screen.findByRole('heading', { name: 'Test Beans' })
    expect(within(card('Test Beans')).getByText('Income saved: Rs 9,000')).toBeInTheDocument()
    expect(within(card('Test Chilli')).getByText('No income saved yet.')).toBeInTheDocument()
  })

  it.each([
    { resultLkr: 2750, text: 'Rs 2,750 more than you spent' },
    { resultLkr: -500.5, text: 'Rs 500.50 less than you spent' },
    { resultLkr: 0, text: 'The same as you spent' },
  ])('shows a result of $resultLkr in words, as an estimate', async ({ resultLkr, text }) => {
    answer = () => json(200, [{ ...beans, resultLkr }])
    renderPage()

    await screen.findByRole('heading', { name: 'Test Beans' })
    const beansCard = card('Test Beans')
    expect(within(beansCard).getByText(text)).toBeInTheDocument()
    expect(within(beansCard).getByText('Estimate')).toBeInTheDocument()
    expect(within(beansCard).getByText(/the real result can be different/)).toBeInTheDocument()
  })

  it.each([
    { expenseCount: 0, incomeCount: 0, missing: 'the costs and the income' },
    { expenseCount: 0, incomeCount: 2, missing: 'the costs' },
    { expenseCount: 4, incomeCount: 0, missing: 'the income' },
  ])('shows no result while $missing are missing', async ({ missing, ...counts }) => {
    answer = () => json(200, [{ ...beans, ...counts, resultLkr: null }])
    renderPage()

    expect(
      await screen.findByText(`Not known yet. Save ${missing} of this crop to see an estimate.`),
    ).toBeInTheDocument()
    expect(screen.queryByText(/than you spent|same as you spent/)).not.toBeInTheDocument()
  })

  describe('expected and actual harvest (ATC-029)', () => {
    const kilogram = { nameEn: 'Kilogram', nameSi: 'කිලෝග්‍රෑම්', nameTa: '' }
    const compared: NonNullable<CycleCosts['harvest']> = {
      state: 'COMPARED',
      expected: 1500,
      unit: kilogram,
      harvested: 1380,
      lost: 20.5,
      difference: -120,
    }

    it('shows both numbers, what is still missing and what was lost', async () => {
      answer = () => json(200, [{ ...beans, harvest: compared }])
      renderPage()

      await screen.findByRole('heading', { name: 'Expected and actual harvest' })
      const beansCard = within(card('Test Beans'))
      expect(beansCard.getByText('1,500 Kilogram')).toBeVisible()
      expect(beansCard.getByText('Harvested so far').nextSibling).toHaveTextContent(
        '1,380 Kilogram',
      )
      expect(beansCard.getByText('120 Kilogram still to reach what you expected')).toBeVisible()
      expect(beansCard.getByText('20.5 Kilogram of the harvest was lost.')).toBeVisible()
      expect(beansCard.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '1380')
      // The expected harvest and the result of the money are both estimates
      expect(beansCard.getAllByText('Estimate')).toHaveLength(2)
      expect(await accessibilityProblems()).toEqual([])
    })

    it.each([
      { difference: -120, text: '120 Kilogram less than expected' },
      { difference: 12.5, text: '12.5 Kilogram more than expected' },
      { difference: 0, text: 'The same as expected' },
    ])('says how a finished crop turned out: $text', async ({ difference, text }) => {
      answer = () => json(200, [{ ...oldChilli, harvest: { ...compared, lost: 0, difference } }])
      renderPage()

      expect(await screen.findByText(text)).toBeVisible()
      expect(screen.getByText('You harvested')).toBeVisible()
      expect(screen.queryByText(/was lost/)).not.toBeInTheDocument()
    })

    it.each([
      { state: 'NO_EXPECTATION', cycle: beans, text: /did not save an expected harvest/ },
      { state: 'NO_HARVEST', cycle: beans, text: /Save each harvest in My crops/ },
      { state: 'NO_HARVEST', cycle: oldChilli, text: /there is nothing to compare/ },
      { state: 'DIFFERENT_UNITS', cycle: beans, text: /cannot be compared/ },
    ] as const)('says why there is no comparison: $state', async ({ state, cycle, text }) => {
      answer = () => json(200, [{ ...cycle, harvest: { state } }])
      renderPage()

      expect(await screen.findByText(text)).toBeVisible()
      expect(screen.queryByRole('progressbar')).not.toBeInTheDocument()
    })
  })

  it('adds up only the growing crops at the top', async () => {
    renderPage()

    expect(await screen.findByText('Growing crops so far: Rs 6,250')).toBeInTheDocument()
  })

  it('says when a crop has no costs, and when its plot was removed', async () => {
    renderPage()

    await screen.findByRole('heading', { name: 'Test Chilli' })
    const chilli = card('Test Chilli')
    expect(within(chilli).getByText('Finished')).toBeInTheDocument()
    expect(within(chilli).getByText('On Old Field (plot removed)')).toBeInTheDocument()
    expect(within(chilli).getByText('Rs 0')).toBeInTheDocument()
    expect(within(chilli).getByText('No costs saved yet.')).toBeInTheDocument()
    expect(within(chilli).queryByRole('list')).not.toBeInTheDocument()
  })

  it('shows the crop and kinds of cost in Sinhala', async () => {
    usePreferencesStore.getState().setLanguage('si')
    renderPage()

    expect(await screen.findByRole('heading', { name: 'බෝංචි' })).toBeInTheDocument()
    expect(
      screen.getByRole('heading', { level: 1, name: 'මගේ බෝගවලට ගිය වියදම' }),
    ).toBeInTheDocument()
  })

  it('invites a farmer without crops to plan one', async () => {
    answer = () => json(200, [])
    renderPage()

    expect(await screen.findByText('No crops yet')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Open my crops' })).toHaveAttribute(
      'href',
      '/farm/crops',
    )
  })

  it('offers to try again when the costs cannot be loaded', async () => {
    answer = () => json(500, { status: 500, code: 'INTERNAL_ERROR' })
    renderPage()

    expect(await screen.findByText('Your costs could not be loaded')).toBeInTheDocument()
    answer = () => json(200, [beans])
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByRole('heading', { name: 'Test Beans' })).toBeInTheDocument()
  })

  it('tells someone who is not signed in as a farmer to sign in', async () => {
    answer = () => json(403, { status: 403, code: 'FORBIDDEN' })
    renderPage()

    expect(await screen.findByText('Sign in as a farmer')).toBeInTheDocument()
  })

  it('has no accessibility mistakes (ATC-105)', async () => {
    renderPage()
    await screen.findByRole('heading', { name: 'Test Beans' })

    expect(await accessibilityProblems()).toEqual([])
  })

  it('shows one date when all costs are from the same day (ATC-105)', async () => {
    answer = () =>
      json(200, [{ ...beans, firstExpenseDate: '2026-12-02', lastExpenseDate: '2026-12-02' }])
    renderPage()

    expect(await screen.findByText(/costs saved · Wed 2 Dec$/)).toBeVisible()
  })
})
