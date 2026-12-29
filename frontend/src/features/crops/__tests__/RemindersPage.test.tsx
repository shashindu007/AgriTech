import { onlineManager, QueryClientProvider } from '@tanstack/react-query'
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, MemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createQueryClient } from '../../../app/queryClient'
import { formatUpdatedAt } from '../../../lib/format'
import { usePreferencesStore } from '../../../stores/preferences'
import { accessibilityProblems } from '../../../test/axe'
import type { Reminder } from '../api/reminderQueries'
import { RemindersPage } from '../pages/RemindersPage'

// Made-up crops and plots only (docs/rules/README.md)
const beans = { nameEn: 'Test beans', nameSi: 'පරීක්ෂණ බෝංචි' }

const inDays = (days: number) => new Date(Date.now() + days * 24 * 60 * 60 * 1000).toISOString()

const watering: Reminder = {
  id: 1,
  reminderType: 'WATERING',
  title: null,
  cropCycleId: 21,
  crop: beans,
  plotId: 9,
  plotName: 'North Field',
  placeInUse: true,
  dueAt: inDays(-2),
  repeatEveryDays: 3,
  repeatUntil: null,
  status: 'OPEN',
}
const buySeeds: Reminder = {
  id: 2,
  reminderType: 'OTHER',
  title: 'Buy seeds',
  placeInUse: true,
  dueAt: inDays(3),
  status: 'OPEN',
}

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

type Request = { method: string; path: string; body: unknown }

let open: Reminder[]
let requests: Request[]
let listStatus: number
let placesStatus: number
let placeCalls: number
let offline: boolean
let answer: () => Response

beforeEach(() => {
  open = [watering, buySeeds]
  requests = []
  listStatus = 200
  placesStatus = 200
  placeCalls = 0
  offline = false
  answer = () => json(200, {})
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    const address = String(path)
    if (offline) throw new TypeError('Failed to fetch')
    if (method !== 'GET') {
      const body = init?.body ? (JSON.parse(String(init.body)) as unknown) : undefined
      requests.push({ method, path: address, body })
      return answer()
    }
    if (address === '/api/crops/reminders?status=OPEN') return json(listStatus, open)
    if (address === '/api/crops/reminders?status=DONE') {
      return json(200, [{ ...buySeeds, id: 3, title: 'Old work', status: 'DONE' }])
    }
    placeCalls += 1
    if (placesStatus !== 200) return json(placesStatus, { status: placesStatus })
    if (address === '/api/crops/crop-cycles') {
      return json(200, [
        { id: 21, plotId: 9, plotName: 'North Field', crop: beans, status: 'ACTIVE' },
        { id: 22, plotId: 9, plotName: 'North Field', crop: beans, status: 'COMPLETED' },
      ])
    }
    if (address === '/api/farms/plots') return json(200, [{ id: 9, name: 'North Field' }])
    return json(404, { status: 404 })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  onlineManager.setOnline(true)
  act(() => usePreferencesStore.setState({ language: 'en' }))
})

function renderPage(path = '/farm/reminders') {
  const router = createMemoryRouter([{ path: '/farm/reminders', element: <RemindersPage /> }], {
    initialEntries: [path],
  })
  render(
    <QueryClientProvider client={createQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

/** The phone loses or gets its internet connection. */
function setOffline(value: boolean) {
  offline = value
  act(() => onlineManager.setOnline(!value))
}

const click = (name: string) => userEvent.click(screen.getByRole('button', { name }))

/** The card of a group, for example "Late". */
async function group(name: string) {
  const heading = await screen.findByRole('heading', { name })
  return within(heading.closest('section') as HTMLElement)
}

async function openNewForm() {
  renderPage()
  await userEvent.click(await screen.findByRole('button', { name: 'Add a reminder' }))
  await screen.findByLabelText('Work')
}

describe('My reminders (ATC-036)', () => {
  it('shows late work first', async () => {
    renderPage()

    const late = await group('Late')
    expect(late.getByText('Watering')).toBeInTheDocument()
    expect(late.getByText('Test beans · North Field · Every 3 days')).toBeInTheDocument()
    expect((await group('Next 7 days')).getByText('Buy seeds')).toBeInTheDocument()
    expect(screen.getAllByRole('heading', { level: 2 })[0]).toHaveTextContent('Late')
    expect(screen.queryByText(/already done or was removed/)).not.toBeInTheDocument()
  })

  it('points at the reminder of a notification, or says that it is closed (ATC-085)', async () => {
    const scrolled = vi.fn()
    Element.prototype.scrollIntoView = scrolled
    renderPage(`/farm/reminders?reminder=${buySeeds.id}`)
    await screen.findByText('Buy seeds')
    expect(scrolled).toHaveBeenCalledOnce()
    expect(scrolled.mock.contexts[0]).toHaveTextContent('Buy seeds')
    cleanup()

    renderPage('/farm/reminders?reminder=999')
    expect(await screen.findByText('This work is already done or was removed.')).toBeInTheDocument()
  })

  it('says if and when we tell the farmer (ATC-089)', async () => {
    open = [
      {
        ...watering,
        dueAt: '2026-01-10T00:30:00Z',
        notice: { state: 'SENT', sentAt: '2026-01-10T00:31:00Z' },
      },
      { ...buySeeds, notice: { state: 'PLANNED', sentAt: null } },
    ]
    renderPage()

    expect((await group('Late')).getByText(/^We told you in the app:.*6:01 am$/)).toBeVisible()
    expect(
      (await group('Next 7 days')).getByText('We will tell you in the app at this time.'),
    ).toBeVisible()
    expect(screen.queryByRole('link', { name: 'Notification settings' })).not.toBeInTheDocument()
    expect(await accessibilityProblems()).toEqual([])
  })

  it.each([
    ['SWITCHED_OFF', /switched off, so we will not tell you/],
    ['NOT_SENT', /because reminders were switched off/],
  ] as const)('shows the way to the settings when it is %s (ATC-089)', async (state, text) => {
    open = [{ ...buySeeds, notice: { state, sentAt: null } }]
    renderPage()

    expect(await screen.findByText(text)).toBeVisible()
    expect(screen.getByRole('link', { name: 'Notification settings' })).toHaveAttribute(
      'href',
      '/notifications/settings',
    )
  })

  it('shows the weather only beside open work with a plot in use (ATC-037)', async () => {
    open = [{ ...watering, districtId: 4 }, buySeeds]
    const TaskWeather = ({ plotId, dueAt }: { plotId: number; dueAt: string }) => (
      <p>{`Weather of ${plotId} for ${dueAt}`}</p>
    )
    render(
      <QueryClientProvider client={createQueryClient()}>
        <MemoryRouter>
          <RemindersPage TaskWeather={TaskWeather} />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    const late = await group('Late')
    expect(
      late.getByText(`Weather of ${watering.plotId} for ${watering.dueAt}`),
    ).toBeInTheDocument()
    await click('Show finished work')
    expect(await screen.findByText('Old work')).toBeInTheDocument()
    expect(screen.getAllByText(/^Weather of/)).toHaveLength(1)
  })

  it('adds a repeating reminder for a crop, with the time as Sri Lanka time', async () => {
    await openNewForm()
    await userEvent.selectOptions(screen.getByLabelText('Work'), 'Watering')
    const place = screen.getByLabelText('Crop or plot')
    // The finished crop is not offered
    expect(within(place).getAllByRole('option', { name: /Test beans/ })).toHaveLength(1)
    await userEvent.selectOptions(place, 'Test beans · North Field')
    await userEvent.selectOptions(screen.getByLabelText('Repeat'), 'Every few days')
    await userEvent.type(screen.getByLabelText('Repeat after how many days?'), '3')
    const typed = (screen.getByLabelText('Date and time') as HTMLInputElement).value
    await click('Save reminder')

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(requests[0]).toEqual({
      method: 'POST',
      path: '/api/crops/reminders',
      body: {
        reminderType: 'WATERING',
        title: null,
        cropCycleId: 21,
        plotId: null,
        // 6:00 am in Sri Lanka is 00:30 UTC on the same day
        dueAt: `${typed.slice(0, 10)}T00:30:00.000Z`,
        repeatEveryDays: 3,
        repeatUntil: null,
      },
    })
    await waitFor(() => expect(screen.queryByLabelText('Work')).not.toBeInTheDocument())
  })

  it('says what is missing and sends nothing', async () => {
    await openNewForm()
    await userEvent.selectOptions(screen.getByLabelText('Work'), 'Harvest')
    await click('Save reminder')

    expect(await screen.findByText('Choose the crop or plot.')).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it('changes a late reminder with its saved values', async () => {
    renderPage()
    const late = await group('Late')
    await userEvent.click(late.getByRole('button', { name: 'Change' }))

    expect(await screen.findByLabelText('Crop or plot')).toHaveValue('crop:21')
    expect(screen.getByLabelText('Repeat after how many days?')).toHaveValue('3')
    await userEvent.type(screen.getByLabelText('Title (optional)'), 'Test drip line')
    await click('Save reminder')

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(requests[0]).toMatchObject({
      method: 'PUT',
      path: '/api/crops/reminders/1',
      body: { title: 'Test drip line', cropCycleId: 21, repeatEveryDays: 3 },
    })
  })

  it('keeps the typed form when a save fails', async () => {
    answer = () => json(500, { status: 500 })
    await openNewForm()
    await userEvent.selectOptions(screen.getByLabelText('Work'), 'Other work')
    await userEvent.type(screen.getByLabelText('Title'), 'Weeding')
    await click('Save reminder')

    expect(await screen.findByText(/could not be saved/)).toBeInTheDocument()
    expect(screen.getByLabelText('Title')).toHaveValue('Weeding')
  })

  it('shows the next time after Done, and where to record the work', async () => {
    const next = { ...watering, id: 4, dueAt: inDays(1) }
    answer = () => json(200, { reminder: { ...watering, status: 'DONE' }, next })
    renderPage()
    const late = await group('Late')
    open = [next, buySeeds]
    await userEvent.click(late.getByRole('button', { name: 'Done' }))

    expect(await screen.findByText(`Next time: ${formatUpdatedAt(next.dueAt)}`)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Record this work in My crops' })).toHaveAttribute(
      'href',
      '/farm/crops',
    )
    expect(screen.queryByRole('button', { name: 'Undo' })).not.toBeInTheDocument()
    await waitFor(() =>
      expect(screen.queryByRole('heading', { name: 'Late' })).not.toBeInTheDocument(),
    )
    expect(requests[0].path).toBe('/api/crops/reminders/1/done')
  })

  it('can undo Done for a one-time reminder', async () => {
    open = [buySeeds]
    answer = () => json(200, { reminder: { ...buySeeds, status: 'DONE' }, next: null })
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Done' }))
    answer = () => json(200, buySeeds)
    await userEvent.click(await screen.findByRole('button', { name: 'Undo' }))

    expect(await screen.findByText('The reminder is open again')).toBeInTheDocument()
    expect(requests.map(({ path }) => path)).toEqual([
      '/api/crops/reminders/2/done',
      '/api/crops/reminders/2/reopen',
    ])
    // Only a repeating reminder can be skipped
    expect(screen.queryByRole('button', { name: 'Skip this time' })).not.toBeInTheDocument()
  })

  it('asks before it removes a reminder', async () => {
    answer = () => new Response(null, { status: 204 })
    renderPage()
    const late = await group('Late')
    await userEvent.click(late.getByRole('button', { name: 'Remove' }))
    expect(late.getByText(/It will not repeat any more/)).toBeInTheDocument()
    await userEvent.click(late.getByRole('button', { name: 'Keep it' }))
    expect(requests).toEqual([])

    await userEvent.click(late.getByRole('button', { name: 'Remove' }))
    await userEvent.click(late.getByRole('button', { name: 'Yes, remove' }))
    expect(await screen.findByText('The reminder was removed')).toBeInTheDocument()
    expect(requests).toEqual([
      { method: 'DELETE', path: '/api/crops/reminders/1', body: undefined },
    ])
  })

  it('keeps a reminder of a finished crop and says why it does not repeat', async () => {
    open = [{ ...watering, placeInUse: false }]
    renderPage()

    expect(await screen.findByText(/This crop is finished/)).toBeInTheDocument()
  })

  it('stops with an error when the crops cannot be loaded, and can try again', async () => {
    placesStatus = 500
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Add a reminder' }))

    // Two lists, each asked 3 times by the app's retry rule
    expect(
      await screen.findByText(/crops and plots could not be loaded/, {}, { timeout: 8000 }),
    ).toBeInTheDocument()
    await new Promise((resolve) => setTimeout(resolve, 1500))
    expect(placeCalls).toBe(6)

    placesStatus = 200
    await click('Try again')
    expect(await screen.findByLabelText('Work')).toBeInTheDocument()
  }, 20_000)

  it('says so when the page is opened without internet, and loads when it is back', async () => {
    setOffline(true)
    renderPage()
    expect(
      await screen.findByText('Your reminders could not be loaded', {}, { timeout: 8000 }),
    ).toBeInTheDocument()
    expect(screen.queryByText('Loading…')).not.toBeInTheDocument()

    setOffline(false)
    expect(await screen.findByText('Buy seeds')).toBeInTheDocument()
  }, 15_000)

  it('says so when "Done" is tapped without internet, and does not send it later', async () => {
    renderPage()
    const late = await group('Late')
    setOffline(true)
    await userEvent.click(late.getByRole('button', { name: 'Done' }))
    expect(await screen.findByText(/The change could not be saved/)).toBeInTheDocument()
    expect(late.getByRole('button', { name: 'Done' })).toBeEnabled()

    setOffline(false)
    await new Promise((resolve) => setTimeout(resolve, 300))
    expect(requests).toEqual([])
  })

  it('says so when the form is opened without internet', async () => {
    renderPage()
    await screen.findByText('Buy seeds')
    setOffline(true)
    await click('Add a reminder')

    expect(
      await screen.findByText(/crops and plots could not be loaded/, {}, { timeout: 8000 }),
    ).toBeInTheDocument()
  }, 15_000)

  it('shows a message for a year with 5 digits and sends nothing', async () => {
    await openNewForm()
    await userEvent.selectOptions(screen.getByLabelText('Work'), 'Watering')
    await userEvent.selectOptions(screen.getByLabelText('Crop or plot'), 'North Field')
    fireEvent.change(screen.getByLabelText('Date and time'), {
      target: { value: '20262-12-24T06:00' },
    })
    await click('Save reminder')

    expect(await screen.findByText(/The year has 4 digits/)).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it('shows an error, not an empty list, when the reminders cannot be loaded', async () => {
    listStatus = 403
    renderPage()

    expect(await screen.findByText('Sign in as a farmer')).toBeInTheDocument()
    expect(screen.queryByText('No open reminders')).not.toBeInTheDocument()
  })

  it('shows finished work only when asked', async () => {
    renderPage()
    await screen.findByText('Buy seeds')
    expect(screen.queryByText('Old work')).not.toBeInTheDocument()
    await click('Show finished work')

    const done = await group('Finished work')
    expect(await done.findByText('Old work')).toBeInTheDocument()
    expect(done.queryByRole('button')).not.toBeInTheDocument()
  })

  it('shows the page in Sinhala', async () => {
    act(() => usePreferencesStore.setState({ language: 'si' }))
    renderPage()

    expect(await screen.findByText('ජලය දැමීම')).toBeInTheDocument()
    expect(screen.getByText('පරීක්ෂණ බෝංචි · North Field · දින 3 කට වරක්')).toBeInTheDocument()
  })
})
