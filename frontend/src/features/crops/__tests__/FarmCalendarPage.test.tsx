import { onlineManager, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { REFRESH_URL } from '../../../api/client'
import { createQueryClient } from '../../../app/queryClient'
import { usePreferencesStore } from '../../../stores/preferences'
import type { TimelineItem } from '../api/timelineQueries'
import { FarmCalendarPage } from '../pages/FarmCalendarPage'

// Made-up crops and plots only (docs/rules/README.md)
const beans = { nameEn: 'Test beans', nameSi: 'පරීක්ෂණ බෝංචි' }
const chili = { nameEn: 'Test chili' }
const kilogram = { nameEn: 'Kilogram' }

const cycles = [
  {
    id: 21,
    plotId: 9,
    plotName: 'North Field',
    crop: beans,
    plantingDate: '2026-12-01',
    expectedHarvestDate: '2027-03-01',
    status: 'ACTIVE',
  },
  {
    id: 22,
    plotId: 9,
    plotName: 'North Field',
    crop: chili,
    plantingDate: '2026-05-01',
    expectedHarvestDate: '2027-02-01',
    status: 'COMPLETED',
  },
]

const ofBeans = { cropCycleId: 21, crop: beans, plotName: 'North Field' }

const reminder = (id: number, time: string, more: object = {}): TimelineItem => ({
  kind: 'REMINDER',
  date: time.slice(0, 10),
  time,
  plotName: 'North Field',
  reminder: { id, reminderType: 'WATERING', plotId: 9, status: 'OPEN', dueAt: time, ...more },
})

const lateWatering = reminder(1, '2026-10-02T02:30:00Z')
const lateInMonth = reminder(2, '2026-12-22T02:30:00Z')
const planned = reminder(3, '2026-12-26T02:30:00Z', {
  title: 'Check drip line',
  repeatEveryDays: 3,
})
const weeding: TimelineItem = {
  ...ofBeans,
  kind: 'ACTIVITY',
  date: '2026-12-10',
  activity: { id: 5, activityType: 'WEEDING', activityDate: '2026-12-10', notes: 'Near the well' },
}
const fertilizing: TimelineItem = {
  ...ofBeans,
  kind: 'ACTIVITY',
  date: '2026-12-24',
  activity: {
    id: 6,
    activityType: 'FERTILIZING',
    activityDate: '2026-12-24',
    fertilizer: { productName: 'Urea', quantity: 25, unit: kilogram, costLkr: 1500 },
  },
}
const labour: TimelineItem = {
  ...ofBeans,
  kind: 'EXPENSE',
  date: '2026-12-10',
  expense: { id: 7, category: 'LABOUR', amountLkr: 900, expenseDate: '2026-12-10' },
}

let items: TimelineItem[]
let late: TimelineItem[]
let status: number
let cyclesStatus: number
let offline: boolean
let asked: URLSearchParams[]
let saved: unknown[]

const json = (code: number, body: unknown) => new Response(JSON.stringify(body), { status: code })

beforeEach(() => {
  // Thursday 24 December 2026, 10:20 am in Sri Lanka. Only the date is fixed; timers run.
  vi.useFakeTimers({ now: new Date('2026-12-24T04:50:00Z'), toFake: ['Date'] })
  late = [lateWatering, lateInMonth]
  items = [weeding, labour, lateInMonth, fertilizing, planned]
  status = 200
  cyclesStatus = 200
  offline = false
  asked = []
  saved = []
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    // No session to renew: a 401 means signed out
    if (String(path) === REFRESH_URL) return json(401, { status: 401 })
    const address = String(path)
    if (offline) throw new TypeError('Failed to fetch')
    if (init?.method === 'POST') {
      saved.push(JSON.parse(String(init.body)))
      return json(201, { id: 99 })
    }
    if (address.startsWith('/api/crops/timeline?')) {
      asked.push(new URLSearchParams(address.split('?')[1]))
      return json(status, status === 200 ? { late, items } : { status })
    }
    if (address === '/api/crops/crop-cycles') return json(cyclesStatus, cycles)
    if (address === '/api/farms/plots') return json(200, [{ id: 9, name: 'North Field' }])
    return json(404, { status: 404 })
  })
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
  onlineManager.setOnline(true)
  act(() => usePreferencesStore.setState({ language: 'en' }))
})

function renderPage(query = '') {
  const router = createMemoryRouter([{ path: '/farm/calendar', element: <FarmCalendarPage /> }], {
    initialEntries: [`/farm/calendar${query}`],
  })
  const client = createQueryClient()
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return { router, client }
}

const click = (name: string | RegExp) => userEvent.click(screen.getByRole('button', { name }))

/** The card with this title. */
async function card(name: string) {
  const heading = await screen.findByRole('heading', { level: 3, name })
  return within(heading.closest('section') as HTMLElement)
}

type Part = Awaited<ReturnType<typeof card>>

const entriesOf = (part: Part) => part.getAllByRole('listitem').map((entry) => entry.textContent)

describe('The farm calendar as a list (ATC-024)', () => {
  it('shows late work, today, what is coming and what was before', async () => {
    renderPage()

    expect(entriesOf(await card('Late'))).toHaveLength(2)
    expect((await card('Today')).getByText('Fertilizing')).toBeInTheDocument()
    expect(
      (await card('Coming up, until Sun 31 Jan 2027')).getByText('Check drip line'),
    ).toBeInTheDocument()
    // The late reminder of this month is not here a second time
    expect(entriesOf(await card('Earlier this month'))).toHaveLength(1)
    const titles = screen.getAllByRole('heading', { level: 3 }).map((title) => title.textContent)
    expect(titles[0]).toBe('Late')
    expect(Object.fromEntries(asked[0])).toEqual({ from: '2026-12-01', to: '2027-01-31' })
  })

  it('opens everything that is saved about the work', async () => {
    renderPage()
    const today = await card('Today')
    const entry = today.getByRole('button', { name: /Fertilizing/ })
    expect(entry).toHaveAttribute('aria-expanded', 'false')

    await userEvent.click(entry)

    expect(entry).toHaveAttribute('aria-expanded', 'true')
    expect(today.getByText('Urea')).toBeInTheDocument()
    expect(today.getByText('25 Kilogram')).toBeInTheDocument()
    expect(today.getByText('Rs 1,500')).toBeInTheDocument()
  })

  it('opens a reminder for a whole plot, with a link to change it', async () => {
    renderPage()
    const coming = await card('Coming up, until Sun 31 Jan 2027')
    expect(coming.getByText('Whole plot')).toBeInTheDocument()

    await userEvent.click(coming.getByRole('button', { name: /Check drip line/ }))

    expect(coming.getByText('Every 3 days')).toBeInTheDocument()
    expect(coming.getByText('This is for every crop on the plot.')).toBeInTheDocument()
    expect(coming.getByRole('link', { name: 'Open in my reminders' })).toHaveAttribute(
      'href',
      '/farm/reminders?reminder=3',
    )
  })

  it('shows costs only when the farmer wants them', async () => {
    const { router } = renderPage()
    await card('Earlier this month')
    expect(screen.queryByText('Labour')).not.toBeInTheDocument()

    await click('Show costs')

    expect((await card('Earlier this month')).getByText('Labour')).toBeInTheDocument()
    expect(router.state.location.search).toBe('?costs=1')
  })

  it('asks for one crop, and its harvest date opens that month', async () => {
    renderPage()
    await screen.findByRole('option', { name: /Test beans/ })
    await userEvent.selectOptions(screen.getByLabelText('Crop'), '21')
    await waitFor(() => expect(asked.at(-1)?.get('cropCycleId')).toBe('21'))

    await click(/Expected harvest \(not actual\): Mon 1 Mar 2027/)

    expect(await screen.findByRole('heading', { name: 'March 2027' })).toBeInTheDocument()
    await waitFor(() =>
      expect(Object.fromEntries(asked.at(-1) ?? [])).toEqual({
        from: '2027-03-01',
        to: '2027-03-31',
        cropCycleId: '21',
      }),
    )
  })

  it('does not show the harvest plan of a finished crop', async () => {
    renderPage('?crop=22')

    expect(await screen.findByRole('button', { name: /Planting date: / })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Expected harvest/ })).not.toBeInTheDocument()
  })

  it('says that there are late reminders in another month, and shows them', async () => {
    renderPage('?month=2026-08')
    items = []
    expect(await screen.findByText('Late reminders: 2')).toBeInTheDocument()

    await click('Show them')

    expect(entriesOf(await card('Late'))).toHaveLength(2)
  })
})

describe('The farm calendar as a month', () => {
  it('counts the entries of each day and opens a day', async () => {
    const { router } = renderPage('?view=month')

    const late22 = await screen.findByRole('button', { name: 'Tue 22 Dec, entries: 1, late: 1' })
    // Whole weeks, so also the first days of January
    expect(Object.fromEntries(asked[0])).toEqual({ from: '2026-11-30', to: '2027-01-03' })
    expect(screen.getByRole('button', { name: 'Thu 24 Dec, entries: 1' })).toHaveAttribute(
      'aria-current',
      'date',
    )
    expect((await card('Thu 24 Dec')).getByText('Fertilizing')).toBeInTheDocument()

    await userEvent.click(late22)

    expect((await card('Tue 22 Dec')).getByText('Watering')).toBeInTheDocument()
    expect(late22).toHaveAttribute('aria-pressed', 'true')
    expect(router.state.location.search).toBe('?view=month&month=2026-12&day=2026-12-22')
  })

  it('goes to another month and back to today', async () => {
    renderPage('?view=month')
    await click('Next month')
    expect(await screen.findByRole('heading', { name: 'January 2027' })).toBeInTheDocument()
    expect(await card('Fri 1 Jan 2027')).toBeTruthy()

    await click('Today')

    expect(await screen.findByRole('heading', { name: 'December 2026' })).toBeInTheDocument()
  })

  it('adds a reminder on the chosen day for the chosen crop', async () => {
    renderPage('?view=month&crop=21')
    await screen.findByRole('option', { name: /Test beans/ })
    await userEvent.click(await screen.findByRole('button', { name: /^Mon 28 Dec/ }))
    await click('Add a reminder on Mon 28 Dec')

    expect(await screen.findByLabelText('Date and time')).toHaveValue('2026-12-28T06:00')
    expect(screen.getByLabelText('Crop or plot')).toHaveValue('crop:21')
    await userEvent.selectOptions(screen.getByLabelText('Work'), 'Watering')
    const before = asked.length
    await click('Save reminder')

    expect(await screen.findByText('The reminder is saved.')).toBeInTheDocument()
    expect(saved).toEqual([
      expect.objectContaining({ cropCycleId: 21, dueAt: '2026-12-28T00:30:00.000Z' }),
    ])
    // The calendar loads again, and the focus is not lost
    expect(asked.length).toBeGreaterThan(before)
    expect(document.body).not.toHaveFocus()
  })

  it('offers no reminder on a day that is over', async () => {
    renderPage('?view=month&month=2026-12&day=2026-12-10')

    expect((await card('Thu 10 Dec')).getByText('Weeding')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Add a reminder/ })).not.toBeInTheDocument()
  })
})

describe('When something is wrong', () => {
  it.each(['?month=2026-13', '?month=20262-01', '?month=abc&day=xyz&crop=-1', '?month=1800-01'])(
    'ignores a broken address: %s',
    async (query) => {
      renderPage(query)

      expect(await screen.findByRole('heading', { name: 'December 2026' })).toBeInTheDocument()
      await waitFor(() => expect(asked).toHaveLength(1))
      expect(asked[0].get('from')).toBe('2026-12-01')
    },
  )

  it('says that a crop was not found, and shows all crops again', async () => {
    status = 404
    renderPage('?crop=77')
    expect(await screen.findByText('This crop was not found')).toBeInTheDocument()

    status = 200
    await click('Show all crops')

    expect(await card('Today')).toBeTruthy()
  })

  it.each([401, 403])('asks to sign in as a farmer after a %s', async (code) => {
    status = code
    renderPage()

    expect(await screen.findByText('Sign in as a farmer')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Next month' })).not.toBeInTheDocument()
  })

  it('shows a message without internet, and loads when it is back', async () => {
    offline = true
    act(() => onlineManager.setOnline(false))
    renderPage()
    expect(
      await screen.findByText('Your calendar could not be loaded', undefined, { timeout: 8000 }),
    ).toBeInTheDocument()

    offline = false
    act(() => onlineManager.setOnline(true))

    expect(await card('Today')).toBeTruthy()
  }, 15_000)

  it('keeps the entries when only a reload fails, and says that they may be old', async () => {
    const { client } = renderPage()
    await card('Today')
    status = 400

    await act(() => client.invalidateQueries({ queryKey: ['crops', 'reminders'] }))

    expect(await screen.findByText(/This calendar may be old/)).toBeInTheDocument()
    expect((await card('Today')).getByText('Fertilizing')).toBeInTheDocument()
  })

  it('still shows the calendar when the list of crops fails', async () => {
    cyclesStatus = 400
    renderPage()

    expect(await screen.findByText(/you cannot choose one now/)).toBeInTheDocument()
    expect(await card('Today')).toBeTruthy()
  })
})

it('opens the page that has the crop: growing or finished (ATC-025)', async () => {
  const ofChili = { ...fertilizing, cropCycleId: 22, crop: chili }
  items = [fertilizing, { ...ofChili, activity: { ...ofChili.activity, id: 8 } }]
  renderPage()
  const today = await card('Today')
  const [growing, finished] = today.getAllByRole('button')

  await userEvent.click(growing)
  expect(today.getByRole('link', { name: 'Open my crops' })).toHaveAttribute('href', '/farm/crops')
  await userEvent.click(finished)
  expect(today.getByRole('link', { name: 'Open my previous crops' })).toHaveAttribute(
    'href',
    '/farm/crops/history',
  )
})

it('is in Sinhala, with the crop names', async () => {
  act(() => usePreferencesStore.setState({ language: 'si' }))
  renderPage()

  expect(await screen.findByRole('heading', { name: 'මගේ ගොවිපළ දින දර්ශනය' })).toBeInTheDocument()
  expect((await card('අද')).getByText('පරීක්ෂණ බෝංචි · North Field')).toBeInTheDocument()
})
