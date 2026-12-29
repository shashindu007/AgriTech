import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import i18n from '../../../i18n'
import { accessibilityProblems } from '../../../test/axe'
import type { AuditLogEntry } from '../api/auditQueries'
import type { TradeHistory } from '../api/tradeQueries'
import { TradeHistoryPage } from '../pages/TradeHistoryPage'

const FARMER = { id: 3, name: 'Test Farmer' }
const BUYER = { id: 4, name: 'Test Buyer' }

const step = (id: number, action: string, values: Partial<AuditLogEntry>): AuditLogEntry => ({
  id,
  action,
  entity: action.startsWith('ORDER') ? 'orders' : 'offers',
  entityId: 7,
  actorId: null,
  actorName: null,
  reason: null,
  before: null,
  after: null,
  createdAt: '2026-12-23T03:40:00Z',
  ...values,
})
const by = ({ id, name }: typeof FARMER) => ({ actorId: id, actorName: name })

const terms = {
  pricePerUnit: 150.5,
  quantity: 40.0,
  total: 6020,
  expiresAt: '2026-12-31T18:29:59Z',
  notes: 'GIVEN',
}

// A made-up sale
const sale: TradeHistory = {
  offerId: 7,
  offerStatus: 'ACCEPTED',
  orderId: 5,
  orderStatus: 'COMPLETED',
  listingId: 2,
  crop: { nameEn: 'Test Beans', nameSi: 'පරීක්ෂණ බෝංචි' },
  unit: { nameEn: 'Kilogram', nameSi: 'කිලෝග්‍රෑම්' },
  farmer: FARMER,
  buyer: BUYER,
  changes: [
    step(1, 'OFFER_SENT', { ...by(BUYER), after: terms }),
    step(2, 'OFFER_CHANGED', {
      ...by(BUYER),
      before: terms,
      after: { ...terms, pricePerUnit: 160, total: 6400, notes: 'CHANGED' },
    }),
    step(3, 'ORDER_COMPLETED', {
      ...by(FARMER),
      before: { status: 'READY_FOR_COLLECTION', quantity: 40, total: 6400 },
      after: { status: 'COMPLETED', quantity: 38.5, total: 6160 },
    }),
  ],
}
const endedOffer: TradeHistory = {
  ...sale,
  offerStatus: 'REJECTED',
  orderId: null,
  orderStatus: null,
  changes: [
    step(4, 'OFFER_ENDED', {
      before: { status: 'PENDING' },
      after: { status: 'REJECTED', because: 'LISTING_REMOVED' },
    }),
  ],
}

let answers: Record<string, () => Response>
let requests: string[]

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

beforeEach(() => {
  requests = []
  answers = {
    '/api/admin/orders/5/history': () => json(200, sale),
    '/api/admin/offers/7/history': () => json(200, endedOffer),
  }
  vi.stubGlobal('fetch', async (path: string) => {
    requests.push(path)
    return answers[path]?.() ?? json(404, { status: 404 })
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

function renderPage(path = '/admin/trades') {
  return render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <MemoryRouter initialEntries={[path]}>
        <TradeHistoryPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const steps = async () =>
  within(await screen.findByRole('list', { name: 'What happened' })).getAllByRole('listitem')

describe('Offer and order history (ATC-075)', () => {
  it('asks for a number first and loads nothing', () => {
    renderPage()

    expect(screen.getByRole('textbox', { name: 'Number' })).toHaveValue('')
    expect(requests).toEqual([])
  })

  it('finds an order by its number', async () => {
    renderPage()

    await userEvent.type(screen.getByRole('textbox', { name: 'Number' }), '5')
    await userEvent.click(screen.getByRole('button', { name: 'Show the history' }))

    expect(await screen.findByRole('heading', { name: 'Test Beans' })).toBeInTheDocument()
    expect(requests).toEqual(['/api/admin/orders/5/history'])
    expect(screen.getByText('Order 5')).toBeInTheDocument()
    expect(screen.getByText('Offer 7')).toBeInTheDocument()
    expect(screen.getByText('Test Farmer (user 3)')).toBeInTheDocument()
    expect(screen.getByText('Test Buyer (user 4)')).toBeInTheDocument()
  })

  it('finds an offer by its number', async () => {
    renderPage()

    await userEvent.selectOptions(
      screen.getByRole('combobox', { name: 'What do you have?' }),
      'An offer number',
    )
    await userEvent.type(screen.getByRole('textbox', { name: 'Number' }), '7')
    await userEvent.click(screen.getByRole('button', { name: 'Show the history' }))

    expect(await screen.findByText('None: the offer was not accepted')).toBeInTheDocument()
    expect(requests).toEqual(['/api/admin/offers/7/history'])
  })

  it('explains a wrong number and does not ask the server', async () => {
    renderPage()

    await userEvent.type(screen.getByRole('textbox', { name: 'Number' }), 'ten')
    await userEvent.click(screen.getByRole('button', { name: 'Show the history' }))

    expect(await screen.findByText('Enter a whole number above 0.')).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it('ignores a number in the address that cannot exist', () => {
    renderPage('/admin/trades?kind=users&id=../1')

    expect(screen.getByRole('combobox', { name: 'What do you have?' })).toHaveValue('orders')
    expect(requests).toEqual([])
  })

  it('tells every step in plain words: who, when, the values and what they were', async () => {
    renderPage('/admin/trades?kind=orders&id=5')

    const [sent, changed, completed] = await steps()
    expect(sent).toHaveTextContent('Offer sent')
    expect(sent).toHaveTextContent('Buyer Test Buyer · Wed 23 Dec, 9:10 am')
    expect(sent).toHaveTextContent('PriceRs 150.50 / Kilogram')
    expect(sent).toHaveTextContent('Quantity40 Kilogram')
    expect(sent).toHaveTextContent('Open untilThu 31 Dec, 11:59 pm')
    expect(sent).toHaveTextContent('NotesWith notes')
    expect(sent).not.toHaveTextContent('was')

    expect(changed).toHaveTextContent('PriceRs 160 / Kilogram(was Rs 150.50 / Kilogram)')
    expect(changed).toHaveTextContent('Quantity40 KilogramTotal')
    expect(changed).toHaveTextContent('NotesNotes changed')

    expect(completed).toHaveTextContent('Farmer Test Farmer')
    expect(completed).toHaveTextContent('Quantity38.5 Kilogram(was 40 Kilogram)')
    expect(completed).toHaveTextContent('TotalRs 6,160(was Rs 6,400)')
    expect(completed).not.toHaveTextContent('READY_FOR_COLLECTION')
  })

  it('says why the system closed an offer', async () => {
    renderPage('/admin/trades?kind=offers&id=7')

    const [ended] = await steps()
    expect(ended).toHaveTextContent('Offer closed by the system')
    expect(ended).toHaveTextContent('By the system')
    expect(ended).toHaveTextContent('The listing was removed.')
  })

  it('names another person with the user ID, and an action it does not know by its code', async () => {
    answers['/api/admin/orders/5/history'] = () =>
      json(200, { ...sale, changes: [step(9, 'ORDER_NEW_STEP', { actorId: 8, actorName: null })] })
    renderPage('/admin/trades?kind=orders&id=5')

    const [unknown] = await steps()
    expect(unknown).toHaveTextContent('ORDER_NEW_STEP')
    expect(unknown).toHaveTextContent('By a removed account (user 8)')
  })

  it('says that older steps were not recorded', async () => {
    answers['/api/admin/orders/5/history'] = () => json(200, { ...sale, changes: [] })
    renderPage('/admin/trades?kind=orders&id=5')

    expect(await screen.findByText('No recorded steps')).toBeInTheDocument()
    expect(screen.getByText(/Earlier steps are missing/)).toBeInTheDocument()
  })

  it.each([
    [404, 'There is no order 5'],
    [403, 'Only administrators can see this history'],
    [500, /The history could not be loaded/],
  ])('explains the answer %i', async (status, text) => {
    answers['/api/admin/orders/5/history'] = () => json(status, { status })
    renderPage('/admin/trades?kind=orders&id=5')

    expect(await screen.findByText(text)).toBeInTheDocument()
  })

  it('works in Sinhala', async () => {
    await i18n.changeLanguage('si')
    renderPage('/admin/trades?kind=orders&id=5')

    expect(await screen.findByRole('heading', { name: 'පරීක්ෂණ බෝංචි' })).toBeInTheDocument()
    expect(screen.getByText('මිල යෝජනාව යැව්වා')).toBeInTheDocument()
  })

  it('has no accessibility problems', async () => {
    const { container } = renderPage('/admin/trades?kind=orders&id=5')
    await steps()

    expect(await accessibilityProblems(container)).toEqual([])
  })
})
