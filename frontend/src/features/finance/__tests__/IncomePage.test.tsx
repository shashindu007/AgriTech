import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { todayInSriLanka } from '../../../lib/format'
import { usePreferencesStore } from '../../../stores/preferences'
import type { CycleCosts, Income } from '../api/queries'
import { accessibilityProblems } from '../../../test/axe'
import { IncomePage } from '../pages/IncomePage'

// Made-up crops and amounts only (docs/rules/README.md)
const beans: CycleCosts = {
  cropCycleId: 21,
  crop: { nameEn: 'Test Beans', nameSi: 'බෝංචි', nameTa: '' },
  plotName: 'North Field',
  status: 'COMPLETED',
  plantingDate: '2026-12-01',
}

const sale: Income = {
  id: 1,
  source: 'SALE',
  incomeDate: '2026-12-10',
  amountLkr: 12500.5,
  cropCycleId: 21,
  crop: beans.crop,
  plotName: 'North Field',
  description: 'Test shop',
}

const other: Income = { id: 2, source: 'OTHER', incomeDate: '2026-12-08', amountLkr: 800 }

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
  })
}

/** What the server has and answers; a test can change these before or during a visit */
let income: Income[]
let listAnswer: () => Response
let cyclesAnswer: () => Response
let saveAnswer: () => Response
let sent: unknown[]

beforeEach(() => {
  income = [sale, other]
  listAnswer = () => json(200, income)
  cyclesAnswer = () => json(200, [beans])
  saveAnswer = () => {
    income = [{ ...other, id: 3, amountLkr: 200 }, ...income]
    return json(201, income[0])
  }
  sent = []
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    if (String(path) === '/api/finance/cycles') return cyclesAnswer()
    if (String(path) !== '/api/finance/income') return json(404, { status: 404 })
    if (init?.method !== 'POST') return listAnswer()
    sent.push(JSON.parse(String(init.body)))
    return saveAnswer()
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  usePreferencesStore.getState().setLanguage('en')
})

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: '/farm/income', element: <IncomePage /> }], {
    initialEntries: ['/farm/income'],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

async function openForm() {
  await userEvent.click(await screen.findByRole('button', { name: 'Add income' }))
}

const save = () => userEvent.click(screen.getByRole('button', { name: 'Save income' }))

describe('My income', () => {
  it('lists the saved income with its crop and the total', async () => {
    renderPage()

    const rows = within(await screen.findByRole('list', { name: 'Saved income' })).getAllByRole(
      'listitem',
    )
    expect(rows).toHaveLength(2)
    expect(within(rows[0]).getByText('Produce sale')).toBeInTheDocument()
    expect(within(rows[0]).getByText('Rs 12,500.50')).toBeInTheDocument()
    expect(within(rows[0]).getByText(/Test Beans on North Field/)).toBeInTheDocument()
    expect(within(rows[0]).getByText('Test shop')).toBeInTheDocument()
    expect(within(rows[1]).getByText('Other income')).toBeInTheDocument()
    expect(screen.getByText('Rs 13,300.50')).toBeInTheDocument()
  })

  it('marks only the sales that the app added', async () => {
    income = [{ ...sale, id: 4, orderId: 7, description: null }, sale, other]
    renderPage()

    const rows = within(await screen.findByRole('list', { name: 'Saved income' })).getAllByRole(
      'listitem',
    )
    expect(within(rows[0]).getByText('Sold in the app')).toBeInTheDocument()
    expect(screen.getAllByText('Sold in the app')).toHaveLength(1)
  })

  it('saves a sale of a finished crop', async () => {
    renderPage()
    await openForm()

    await userEvent.selectOptions(screen.getByLabelText('Income type'), 'Produce sale')
    expect(screen.getByText(/Add only sales made outside this app/)).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Amount (Rs)'), '1500.50')
    await userEvent.selectOptions(await screen.findByLabelText('Crop (optional)'), '21')
    await userEvent.type(screen.getByLabelText('Details (optional)'), 'Test buyer')
    await save()

    expect(await screen.findByText('The income is saved.')).toBeInTheDocument()
    expect(sent).toEqual([
      {
        source: 'SALE',
        incomeDate: todayInSriLanka(),
        amountLkr: 1500.5,
        cropCycleId: 21,
        description: 'Test buyer',
      },
    ])
    expect(screen.queryByLabelText('Income type')).not.toBeInTheDocument()
    expect(await screen.findByText('Rs 13,500.50')).toBeInTheDocument()
  })

  it('saves other income without a crop', async () => {
    renderPage()
    await openForm()

    await userEvent.selectOptions(screen.getByLabelText('Income type'), 'Other income')
    await userEvent.type(screen.getByLabelText('Amount (Rs)'), '200')
    await save()

    expect(await screen.findByText('The income is saved.')).toBeInTheDocument()
    expect(sent).toEqual([expect.objectContaining({ cropCycleId: null, description: null })])
  })

  it('says what to fix and sends nothing', async () => {
    renderPage()
    await openForm()

    await save()
    expect(await screen.findByText('Choose the income type.')).toBeInTheDocument()
    expect(screen.getByText('Enter the amount in Rs.')).toBeInTheDocument()

    await userEvent.type(screen.getByLabelText('Amount (Rs)'), '0')
    expect(
      await screen.findByText('Enter an amount above 0, with up to 2 decimals.'),
    ).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it.each([
    [400, /Some details are not correct/],
    [404, /This crop was not found/],
    [500, /The income could not be saved/],
  ])('keeps the form open when the server answers %i', async (status, text) => {
    saveAnswer = () => json(status, { status })
    renderPage()
    await openForm()

    await userEvent.selectOptions(screen.getByLabelText('Income type'), 'Other income')
    await userEvent.type(screen.getByLabelText('Amount (Rs)'), '200')
    await save()

    expect(await screen.findByText(text)).toBeInTheDocument()
    expect(screen.getByLabelText('Amount (Rs)')).toHaveValue('200')
  })

  it('still takes income when the crops cannot be loaded', async () => {
    cyclesAnswer = () => json(500, { status: 500 })
    renderPage()
    await openForm()

    expect(await screen.findByText(/Your crops could not be loaded/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save income' })).toBeEnabled()
  })

  it('invites a farmer without income to add some', async () => {
    income = []
    renderPage()

    expect(await screen.findByText('No income saved yet')).toBeInTheDocument()
    expect(screen.queryByRole('list')).not.toBeInTheDocument()
  })

  it('offers to try again when the income cannot be loaded', async () => {
    listAnswer = () => json(500, { status: 500 })
    renderPage()

    expect(await screen.findByText('Your income could not be loaded')).toBeInTheDocument()
    listAnswer = () => json(200, income)
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByText('Produce sale')).toBeInTheDocument()
  })

  it('tells someone who is not a farmer to sign in', async () => {
    listAnswer = () => json(403, { status: 403 })
    renderPage()

    expect(await screen.findByText('Sign in as a farmer')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Add income' })).not.toBeInTheDocument()
  })

  it('shows the page in Sinhala', async () => {
    usePreferencesStore.getState().setLanguage('si')
    renderPage()

    expect(await screen.findByRole('heading', { level: 1, name: 'මගේ ආදායම' })).toBeInTheDocument()
    expect(await screen.findByText(/බෝංචි/)).toBeInTheDocument()
  })

  it('moves to the form and back for somebody without a mouse (ATC-105)', async () => {
    renderPage()
    await openForm()
    expect(document.activeElement).toContainElement(screen.getByLabelText('Amount (Rs)'))
    expect(await accessibilityProblems()).toEqual([])

    await userEvent.click(screen.getByRole('button', { name: 'Close' }))

    expect(document.activeElement).toContainElement(
      screen.getByRole('button', { name: 'Add income' }),
    )
    expect(await accessibilityProblems()).toEqual([])
  })
})
