import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { REFRESH_URL } from '../../../api/client'
import { todayInSriLanka } from '../../../lib/format'
import { usePreferencesStore } from '../../../stores/preferences'
import { comeBack } from '../../../test/comeBack'
import type { CropCycle, Expense, FarmActivity, Harvest, Plot } from '../api/queries'
import { MyCropsPage } from '../pages/MyCropsPage'
import { accessibilityProblems } from '../../../test/axe'

// Made-up crops and plots only (docs/rules/README.md)
const northField: Plot = { id: 9, farmId: 1, name: 'North Field' }

const beans: CropCycle = {
  id: 21,
  plotId: 9,
  plotName: 'North Field',
  cropId: 3,
  crop: { nameEn: 'Test beans', nameSi: 'පරීක්ෂණ බෝංචි' },
  varietyId: 31,
  variety: { nameEn: 'Test green' },
  season: 'MAHA',
  plantingDate: '2020-12-01',
  expectedHarvestDate: '2021-03-01',
  plannedQuantity: 1250.5,
  plannedUnitId: 5,
  plannedUnit: { nameEn: 'Kilogram', nameSi: 'කිලෝග්‍රෑම්' },
  currentStage: 'GROWING',
  status: 'ACTIVE',
  notes: 'Test note',
}

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status })
}

type Request = { method: string; path: string; body: unknown }

let cycles: CropCycle[]
let plots: Plot[]
let varieties: unknown[]
let requests: Request[]
let stageStatus: number
let activities: FarmActivity[]
let activityStatus: number
let expenses: Expense[]
let expenseStatus: number
let harvests: Harvest[]
let harvestStatus: number
let gradeStatus: number
/** The answer to the next save; a success when not set */
let saveAnswer: (() => Response) | undefined
/** When set, both lists fail with this status */
let listStatus: number | undefined
let listsFailed: number
/** The variety list or the units fail with 500; how often they were asked is counted */
let choicesFail: 'varieties' | 'units' | undefined
let choicesAsked: number

beforeEach(() => {
  cycles = []
  plots = [northField]
  varieties = [{ id: 31, cropId: 3, nameEn: 'Test green', active: true }]
  requests = []
  stageStatus = 200
  activities = []
  activityStatus = 200
  expenses = []
  expenseStatus = 200
  harvests = []
  harvestStatus = 200
  gradeStatus = 200
  saveAnswer = undefined
  listStatus = undefined
  listsFailed = 0
  choicesFail = undefined
  choicesAsked = 0
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    // No session to renew: a 401 means signed out
    if (String(path) === REFRESH_URL) return json(401, { status: 401 })
    const method = init?.method ?? 'GET'
    const address = String(path)
    if (method !== 'GET') {
      requests.push({ method, path: address, body: JSON.parse(String(init?.body)) })
      return saveAnswer ? saveAnswer() : json(method === 'POST' ? 201 : 200, beans)
    }
    if (address === '/api/crops/crops') {
      return json(200, [{ id: 3, nameEn: 'Test beans', active: true }])
    }
    if (choicesFail && address.endsWith(`/${choicesFail}`)) {
      choicesAsked += 1
      return json(500, { status: 500 })
    }
    if (address === '/api/crops/crops/3/varieties') return json(200, varieties)
    if (address === '/api/shared/units') {
      return json(200, [
        { id: 5, code: 'KG', kind: 'WEIGHT', nameEn: 'Kilogram' },
        { id: 8, code: 'L', kind: 'VOLUME', nameEn: 'Litre' },
        { id: 9, code: 'PIECE', kind: 'COUNT', nameEn: 'Piece' },
      ])
    }
    if (address === '/api/crops/crop-cycles/21/stage-changes') {
      return json(stageStatus, [
        { stage: 'LAND_PREP', changedAt: '2020-11-20T05:00:00Z' },
        { stage: 'GROWING', changedAt: '2020-12-10T05:00:00Z' },
      ])
    }
    if (address === '/api/crops/crop-cycles/21/activities') return json(activityStatus, activities)
    if (address === '/api/crops/crop-cycles/21/expenses') return json(expenseStatus, expenses)
    if (address.endsWith('/photos')) return json(200, [])
    if (address === '/api/crops/crop-cycles/21/harvests') return json(harvestStatus, harvests)
    if (address === '/api/crops/crops/3/quality-grades') {
      return json(gradeStatus, [
        { id: 1, code: 'A' },
        { id: 2, code: 'B', description: 'Test description' },
      ])
    }
    if (listStatus) {
      listsFailed += 1
      return json(listStatus, { status: listStatus })
    }
    if (address === '/api/crops/crop-cycles') return json(200, cycles)
    if (address === '/api/farms/plots') return json(200, plots)
    return json(404, { status: 404, code: 'NOT_FOUND' })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(
    [{ path: '/farm/crops', element: <MyCropsPage weatherAlerts={<p>Test alerts</p>} /> }],
    {
      initialEntries: ['/farm/crops'],
    },
  )
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

async function planBeans() {
  await userEvent.click(await screen.findByRole('button', { name: 'Plan a crop' }))
  await userEvent.selectOptions(screen.getByLabelText('Plot'), 'North Field')
  await userEvent.selectOptions(
    screen.getByLabelText('Crop'),
    await screen.findByRole('option', { name: 'Test beans' }),
  )
  await userEvent.type(screen.getByLabelText('Planting date'), '2026-12-01')
  await userEvent.type(screen.getByLabelText('Expected harvest date'), '2027-03-01')
}

const saveCrop = () => userEvent.click(screen.getByRole('button', { name: 'Save crop' }))

describe('My crops page (ATC-016)', () => {
  it('asks a farmer without plots to add one first', async () => {
    plots = []
    renderPage()

    expect(await screen.findByText('Add a plot first')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Open my farm' })).toHaveAttribute('href', '/farm')
    expect(screen.queryByRole('button', { name: 'Plan a crop' })).not.toBeInTheDocument()
  })

  it('shows the weather alerts only to a farmer with crops (ATC-034)', async () => {
    renderPage()
    expect(await screen.findByRole('button', { name: 'Plan a crop' })).toBeInTheDocument()
    expect(screen.queryByText('Test alerts')).not.toBeInTheDocument()
    cleanup()

    cycles = [beans]
    renderPage()
    expect(await screen.findByText('Test alerts')).toBeInTheDocument()
  })

  it('shows a crop with its plot, stage, dates and expected harvest', async () => {
    cycles = [beans]
    renderPage()

    const heading = await screen.findByRole('heading', { name: 'Test beans' })
    const card = within(heading.closest('section') as HTMLElement)
    expect(card.getByText('North Field · Test green · Maha')).toBeInTheDocument()
    expect(card.getByText('Growing')).toBeInTheDocument()
    expect(card.getByText('Tue 1 Dec 2020')).toBeInTheDocument()
    expect(card.getByText('Mon 1 Mar 2021')).toBeInTheDocument()
    expect(card.getByText('Expected harvest (not actual)')).toBeInTheDocument()
    expect(card.getByText('1,250.5 Kilogram')).toBeInTheDocument()
    expect(await accessibilityProblems()).toEqual([])
  })

  it('plans a crop, sends empty fields as null and closes the form', async () => {
    renderPage()
    await planBeans()
    cycles = [beans]
    await saveCrop()

    expect(await screen.findByRole('heading', { name: 'Test beans' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save crop' })).not.toBeInTheDocument()
    expect(requests).toEqual([
      {
        method: 'POST',
        path: '/api/crops/crop-cycles',
        body: {
          plotId: 9,
          cropId: 3,
          varietyId: null,
          season: null,
          plantingDate: '2026-12-01',
          expectedHarvestDate: '2027-03-01',
          plannedQuantity: null,
          plannedUnitId: null,
          notes: null,
        },
      },
    ])
  })

  it('shows no expected harvest when none was entered (ATC-021)', async () => {
    cycles = [{ ...beans, plannedQuantity: null, plannedUnitId: null, plannedUnit: undefined }]
    renderPage()

    expect(await screen.findByText('Expected harvest date')).toBeInTheDocument()
    expect(screen.queryByText('Expected harvest (not actual)')).not.toBeInTheDocument()
  })

  it('changes the expected harvest of a saved crop (ATC-021)', async () => {
    cycles = [beans]
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Change plan' }))
    const quantity = await screen.findByLabelText('Expected harvest (optional)')
    expect(quantity).toHaveValue('1250.5')
    expect(
      screen.getByText('How much you expect to harvest. This is not the actual harvest.'),
    ).toBeInTheDocument()

    await userEvent.clear(quantity)
    await userEvent.type(quantity, '900')
    await saveCrop()

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(requests[0]?.body).toMatchObject({ plannedQuantity: 900, plannedUnitId: 5 })
  })

  it('changes the plan with the saved values filled in, without plot and crop', async () => {
    cycles = [beans]
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Change plan' }))

    expect(await screen.findByLabelText('Variety (optional)')).toHaveValue('31')
    expect(screen.getByLabelText('Unit')).toHaveValue('5')
    expect(screen.getByLabelText('Season (optional)')).toHaveValue('MAHA')
    expect(screen.queryByLabelText('Plot')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Crop')).not.toBeInTheDocument()
    await userEvent.clear(screen.getByLabelText('Expected harvest (optional)'))
    await saveCrop()

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(requests[0]).toEqual({
      method: 'PUT',
      path: '/api/crops/crop-cycles/21',
      body: {
        varietyId: 31,
        season: 'MAHA',
        plantingDate: '2020-12-01',
        expectedHarvestDate: '2021-03-01',
        plannedQuantity: null,
        plannedUnitId: null,
        notes: 'Test note',
      },
    })
  })

  it('keeps a variety that was deactivated later', async () => {
    cycles = [beans]
    varieties = []
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Change plan' }))

    expect(await screen.findByLabelText('Variety (optional)')).toHaveValue('31')
    expect(screen.getByRole('option', { name: 'Test green' })).toBeInTheDocument()
  })

  it.each([
    [400, 'The server did not accept the form. Check the fields and try again.'],
    [
      404,
      'This crop or plot was not found. It may have been removed. Reload the page to see your crops.',
    ],
    [409, 'This crop is finished, so its plan cannot be changed.'],
    [500, 'The crop could not be saved. Check your internet connection and try again.'],
  ])('keeps the form open and says why a save failed (%i)', async (status, text) => {
    saveAnswer = () => json(status, { status })
    renderPage()
    await planBeans()
    await saveCrop()

    expect(await screen.findByText(text)).toBeInTheDocument()
    expect(screen.getByLabelText('Planting date')).toHaveValue('2026-12-01')
  })

  it.each(['varieties', 'units'] as const)(
    'says when the %s did not load, asks once, and can try again',
    async (list) => {
      cycles = [beans]
      choicesFail = list
      renderPage()
      await userEvent.click(await screen.findByRole('button', { name: 'Change plan' }))

      expect(await screen.findByText(/lists for this form could not be loaded/)).toBeInTheDocument()
      // Long enough for the old page to ask many times
      await new Promise((resolve) => setTimeout(resolve, 200))
      expect(choicesAsked).toBe(1)
      expect(screen.getByText(/lists for this form could not be loaded/)).toBeInTheDocument()

      choicesFail = undefined
      await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
      expect(await screen.findByLabelText('Variety (optional)')).toHaveValue('31')
      expect(screen.getByLabelText('Unit')).toHaveValue('5')
    },
  )

  it('says how to fix a planting date after the first harvest', async () => {
    cycles = [beans]
    saveAnswer = () =>
      json(400, {
        status: 400,
        code: 'VALIDATION_FAILED',
        errors: [{ field: 'plantingDate', message: 'Test message' }],
      })
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Change plan' }))
    await screen.findByLabelText('Planting date')
    await saveCrop()

    expect(
      await screen.findByText(
        'The planting date cannot be after your first saved harvest. Choose the date of that harvest or an earlier one.',
      ),
    ).toBeInTheDocument()
  })

  it('keeps a unit that was deactivated later', async () => {
    cycles = [{ ...beans, plannedUnitId: 6, plannedUnit: { nameEn: 'Old unit' } }]
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Change plan' }))

    const unit = await screen.findByLabelText('Unit')
    expect(unit).toHaveValue('6')
    expect(within(unit).getByRole('option', { name: 'Old unit' })).toBeInTheDocument()
  })

  it('closes the form without saving', async () => {
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Plan a crop' }))
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(screen.getByText('No crops yet')).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it('asks to sign in as a farmer', async () => {
    listStatus = 401
    renderPage()

    expect(await screen.findByText('Sign in as a farmer')).toBeInTheDocument()
  })

  it('can try again when the crops did not load', async () => {
    listStatus = 500
    renderPage()
    const retry = await screen.findByRole('button', { name: 'Try again' })
    listStatus = undefined
    await userEvent.click(retry)

    expect(await screen.findByText('No crops yet')).toBeInTheDocument()
  })

  it('says that the crops may be old when a reload fails (ATC-103)', async () => {
    cycles = [beans]
    renderPage()
    await screen.findByRole('button', { name: 'Plan a crop' })

    listStatus = 503
    comeBack()

    expect(await screen.findByText('This may be out of date')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Plan a crop' })).toBeInTheDocument()
  })

  it('keeps the open form when a save fails and the crops cannot load again', async () => {
    cycles = [beans]
    renderPage()
    await planBeans()
    saveAnswer = () => {
      // The connection is lost: from now on the lists fail too
      listStatus = 503
      return json(503, { status: 503 })
    }
    await saveCrop()

    expect(await screen.findByText(/could not be saved/)).toBeInTheDocument()
    await waitFor(() => expect(listsFailed).toBeGreaterThan(0))
    expect(screen.getByLabelText('Planting date')).toHaveValue('2026-12-01')
    expect(screen.queryByText('Your crops could not be loaded')).not.toBeInTheDocument()

    listStatus = undefined
    saveAnswer = undefined
    await saveCrop()
    await waitFor(() =>
      expect(screen.queryByRole('button', { name: 'Save crop' })).not.toBeInTheDocument(),
    )
  })

  it('is shown in Sinhala', async () => {
    usePreferencesStore.setState({ language: 'si' })
    cycles = [beans]
    renderPage()

    expect(await screen.findByRole('heading', { name: 'පරීක්ෂණ බෝංචි' })).toBeInTheDocument()
    expect(screen.getByText('1,250.5 කිලෝග්‍රෑම්')).toBeInTheDocument()
  })
})

describe('Finished crops are on their own page (ATC-025)', () => {
  const carrot: CropCycle = {
    ...beans,
    id: 22,
    crop: { nameEn: 'Test carrot' },
    status: 'COMPLETED',
    currentStage: 'COMPLETED',
  }
  const finishBeans = async () => {
    await userEvent.click(await screen.findByRole('button', { name: 'Change stage' }))
    await userEvent.selectOptions(screen.getByLabelText('New stage'), 'Completed')
    await userEvent.click(screen.getByRole('button', { name: 'Save stage' }))
  }
  const message = /^Test beans is finished, so nothing more can be added/

  it.each(['COMPLETED', 'ABANDONED'] as const)('shows only growing crops (%s)', async (status) => {
    cycles = [beans, { ...carrot, status }]
    renderPage()

    expect(await screen.findByRole('heading', { name: 'Test beans' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Test carrot' })).not.toBeInTheDocument()
    // It was finished before this visit, so there is no news
    expect(screen.queryByText(/is finished/)).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Open my previous crops' })).toHaveAttribute(
      'href',
      '/farm/crops/history',
    )
  })

  it('offers the next crop when all crops are finished', async () => {
    cycles = [carrot]
    renderPage()

    expect(await screen.findByText('No crops growing now')).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: 'Plan a crop' })).toHaveLength(1)
    expect(screen.queryByText('Test alerts')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Plan a crop' }))
    expect(screen.getByLabelText('Planting date')).toBeInTheDocument()
  })

  it('has the link also without plots, but not without access', async () => {
    plots = []
    renderPage()
    expect(await screen.findByText('Add a plot first')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Open my previous crops' })).toBeInTheDocument()
    cleanup()

    listStatus = 403
    renderPage()
    expect(await screen.findByText('Sign in as a farmer')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Open my previous crops' })).not.toBeInTheDocument()
  })

  it('says where a crop went after it was finished, and goes to the message', async () => {
    cycles = [beans]
    renderPage()
    await screen.findByRole('heading', { name: 'Test beans' })
    saveAnswer = () => {
      cycles = [{ ...beans, status: 'COMPLETED', currentStage: 'COMPLETED' }]
      return json(200, cycles[0])
    }
    await finishBeans()

    const news = await screen.findByText(message)
    expect(screen.queryByRole('heading', { name: 'Test beans' })).not.toBeInTheDocument()
    const box = document.activeElement as HTMLElement
    expect(box).toContainElement(news)
    expect(within(box).getByRole('link', { name: 'Open my previous crops' })).toHaveAttribute(
      'href',
      '/farm/crops/history',
    )
    expect(document.activeElement).not.toBe(document.body)
  })

  it('says it also when another phone finished the crop a moment ago', async () => {
    cycles = [beans]
    renderPage()
    await screen.findByRole('heading', { name: 'Test beans' })
    saveAnswer = () => {
      cycles = [{ ...beans, status: 'COMPLETED', currentStage: 'COMPLETED' }]
      return json(409, { status: 409 })
    }
    await userEvent.click(screen.getByRole('button', { name: 'Farm work' }))
    await userEvent.selectOptions(await screen.findByLabelText('Work done'), 'Weeding')
    await userEvent.click(screen.getByRole('button', { name: 'Save work' }))

    expect(await screen.findByText(message)).toBeInTheDocument()
  })

  it('does not take a farmer out of an open form', async () => {
    cycles = [beans]
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Plan a crop' }))
    const notes = screen.getByLabelText(/^Notes/)
    await userEvent.type(notes, 'Test')
    cycles = [{ ...beans, status: 'COMPLETED', currentStage: 'COMPLETED' }]
    act(() => window.dispatchEvent(new Event('visibilitychange')))

    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(notes).toHaveFocus()
    expect(notes).toHaveValue('Test')
  })
})

describe('Crop stages (ATC-017)', () => {
  const openStages = async () => {
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Change stage' }))
  }
  const chooseStage = (name: string) =>
    userEvent.selectOptions(screen.getByLabelText('New stage'), name)
  const saveStage = () => userEvent.click(screen.getByRole('button', { name: 'Save stage' }))

  beforeEach(() => {
    cycles = [beans]
  })

  it('shows when the crop moved to each stage', async () => {
    await openStages()

    const items = await screen.findAllByRole('listitem')
    expect(items.map((item) => item.textContent)).toEqual([
      'Land preparationFri 20 Nov 2020, 10:30 am',
      'GrowingThu 10 Dec 2020, 10:30 am',
    ])
  })

  it('moves the crop to another stage and shows it on the card', async () => {
    await openStages()
    expect(screen.queryByRole('option', { name: 'Growing' })).not.toBeInTheDocument()
    await chooseStage('Flowering')
    cycles = [{ ...beans, currentStage: 'FLOWERING' }]
    await saveStage()

    expect(await screen.findByText('Flowering')).toBeInTheDocument()
    expect(requests).toEqual([
      { method: 'POST', path: '/api/crops/crop-cycles/21/stage', body: { stage: 'FLOWERING' } },
    ])
    expect(screen.queryByRole('button', { name: 'Save stage' })).not.toBeInTheDocument()
  })

  it('asks for a stage before saving', async () => {
    await openStages()
    await saveStage()

    expect(await screen.findByText('Choose the stage.')).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it('warns that completing a crop cannot be undone', async () => {
    await openStages()
    await chooseStage('Completed')

    expect(
      screen.getByText(/^Save all your harvests first\. This finishes the crop/),
    ).toBeInTheDocument()
  })

  it.each([
    [409, 'The stage of this crop was already changed. Check it and try again.'],
    [500, 'The crop could not be saved. Check your internet connection and try again.'],
  ])('says why the stage was not saved (%i)', async (status, text) => {
    saveAnswer = () => json(status, { status })
    await openStages()
    await chooseStage('Flowering')
    await saveStage()

    expect(await screen.findByText(text)).toBeInTheDocument()
  })

  it('says when the dates did not load', async () => {
    stageStatus = 500
    await openStages()

    expect(await screen.findByText(/The stage dates could not be loaded/)).toBeInTheDocument()
  })
})

describe('Farm work (ATC-018)', () => {
  const watering: FarmActivity = {
    id: 1,
    activityType: 'WATERING',
    activityDate: '2020-12-10',
    waterAmount: 1200.5,
    waterUnitId: 8,
    waterUnit: { nameEn: 'Litre' },
    notes: 'Test drip line',
  }
  const openWork = async () => {
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Farm work' }))
    await screen.findByLabelText('Work done')
  }
  const chooseWork = (name: string) =>
    userEvent.selectOptions(screen.getByLabelText('Work done'), name)
  const saveWork = () => userEvent.click(screen.getByRole('button', { name: 'Save work' }))

  beforeEach(() => {
    cycles = [beans]
  })

  it('shows the saved work with its date, water and notes', async () => {
    activities = [watering]
    await openWork()

    const item = await screen.findByRole('listitem')
    expect(item).toHaveTextContent('Watering')
    expect(item).toHaveTextContent('Thu 10 Dec 2020')
    expect(item).toHaveTextContent('1,200.5 Litre')
    expect(item).toHaveTextContent('Test drip line')
  })

  it('says when there is no work yet, and when it did not load', async () => {
    await openWork()
    expect(await screen.findByText(/No work saved yet/)).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Close' }))
    activityStatus = 500
    await userEvent.click(screen.getByRole('button', { name: 'Farm work' }))
    expect(await screen.findByText(/The work could not be loaded/)).toBeInTheDocument()
  })

  it('shows the latest five first and the rest when asked', async () => {
    activities = Array.from({ length: 7 }, (_, index) => ({ ...watering, id: index + 1 }))
    await openWork()

    expect(await screen.findAllByRole('listitem')).toHaveLength(5)
    await userEvent.click(screen.getByRole('button', { name: 'Show all (7)' }))
    expect(screen.getAllByRole('listitem')).toHaveLength(7)
  })

  it('saves watering with its amount, and empties the form', async () => {
    saveAnswer = () => json(201, watering)
    await openWork()
    await chooseWork('Watering')
    await userEvent.type(screen.getByLabelText('Water amount (optional)'), '1200.5')
    await saveWork()
    expect(await screen.findByText('Choose the unit.')).toBeInTheDocument()

    await userEvent.selectOptions(screen.getByLabelText('Unit'), 'Litre')
    activities = [watering]
    await saveWork()

    expect(await screen.findByText('The work is saved.')).toBeInTheDocument()
    expect(await screen.findByRole('listitem')).toHaveTextContent('1,200.5 Litre')
    expect(screen.getByLabelText('Work done')).toHaveValue('')
    expect(requests).toEqual([
      {
        method: 'POST',
        path: '/api/crops/crop-cycles/21/activities',
        body: {
          activityType: 'WATERING',
          activityDate: todayInSriLanka(),
          waterAmount: 1200.5,
          waterUnitId: 8,
          notes: null,
        },
      },
    ])
  })

  it('forgets the water amount when the work is changed', async () => {
    await openWork()
    await chooseWork('Watering')
    await userEvent.type(screen.getByLabelText('Water amount (optional)'), 'abc')
    await chooseWork('Weeding')
    expect(screen.queryByLabelText('Water amount (optional)')).not.toBeInTheDocument()
    await saveWork()

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(requests[0].body).toMatchObject({
      activityType: 'WEEDING',
      waterAmount: null,
      waterUnitId: null,
    })
  })

  it('needs the kind of work', async () => {
    await openWork()
    await saveWork()

    expect(await screen.findByText('Choose the work done.')).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it.each([
    [409, 'This crop is finished, so no work can be added.'],
    [
      404,
      'This crop or plot was not found. It may have been removed. Reload the page to see your crops.',
    ],
    [500, 'The work could not be saved. Check your internet connection and try again.'],
  ])('says why the work was not saved (%i)', async (status, text) => {
    saveAnswer = () => json(status, { status })
    await openWork()
    await chooseWork('Weeding')
    await saveWork()

    expect(await screen.findByText(text)).toBeInTheDocument()
  })
})

describe('Fertilizer records (ATC-019)', () => {
  const use: FarmActivity = {
    id: 7,
    activityType: 'FERTILIZING',
    activityDate: '2020-12-10',
    fertilizer: {
      productName: 'Test fertilizer',
      quantity: 25.5,
      unitId: 5,
      unit: { nameEn: 'Kilogram' },
      costLkr: 1500.5,
    },
  }
  const openFertilizer = async () => {
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Farm work' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Fertilizer' }))
  }
  const fillIn = async () => {
    await userEvent.type(screen.getByLabelText('Fertilizer type'), 'Test fertilizer')
    await userEvent.type(screen.getByLabelText('Amount used'), '25.5')
    await userEvent.selectOptions(
      screen.getByLabelText('Unit'),
      await screen.findByRole('option', { name: 'Kilogram' }),
    )
  }
  const saveUse = () => userEvent.click(screen.getByRole('button', { name: 'Save fertilizer' }))

  beforeEach(() => {
    cycles = [beans]
  })

  it('shows used fertilizer with its amount and cost, or without a cost', async () => {
    activities = [use, { ...use, id: 8, fertilizer: { ...use.fertilizer, costLkr: null } }]
    await openFertilizer()

    const items = await screen.findAllByRole('listitem')
    expect(items[0]).toHaveTextContent('Test fertilizer · 25.5 Kilogram · Rs 1,500.50')
    expect(items[1]).toHaveTextContent('Test fertilizer · 25.5 Kilogram')
    expect(items[1]).not.toHaveTextContent('Rs')
  })

  it('saves the use with its cost, and empties the form', async () => {
    saveAnswer = () => json(201, use)
    await openFertilizer()
    await fillIn()
    await userEvent.type(screen.getByLabelText('Cost in Rs (optional)'), '1500.50')
    await saveUse()

    expect(await screen.findByText('The work is saved.')).toBeInTheDocument()
    expect(screen.getByLabelText('Fertilizer type')).toHaveValue('')
    expect(requests).toEqual([
      {
        method: 'POST',
        path: '/api/crops/crop-cycles/21/fertilizer-uses',
        body: {
          productName: 'Test fertilizer',
          quantity: 25.5,
          unitId: 5,
          applicationDate: todayInSriLanka(),
          costLkr: 1500.5,
        },
      },
    ])
  })

  it('sends no cost when it is left empty', async () => {
    await openFertilizer()
    await fillIn()
    await saveUse()

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(requests[0].body).toMatchObject({ costLkr: null })
  })

  it('needs the type, amount and unit', async () => {
    await openFertilizer()
    await saveUse()

    expect(await screen.findByText('Enter the fertilizer type.')).toBeInTheDocument()
    expect(screen.getByText('Enter the amount.')).toBeInTheDocument()
    expect(screen.getByText('Choose the unit.')).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it('says why it was not saved, and forgets it on the other form', async () => {
    saveAnswer = () => json(409, { status: 409 })
    await openFertilizer()
    await fillIn()
    await saveUse()
    const text = 'This crop is finished, so no work can be added.'
    expect(await screen.findByText(text)).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Farm work' }))
    expect(screen.queryByText(text)).not.toBeInTheDocument()
    expect(screen.getByLabelText('Work done')).toBeInTheDocument()
  })
})

describe('Costs (ATC-020)', () => {
  const labour: Expense = {
    id: 4,
    category: 'LABOUR',
    expenseDate: '2020-12-10',
    amountLkr: 2500.5,
    description: 'Test details',
  }
  const openCosts = async () => {
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Costs' }))
    await screen.findByLabelText('Cost type')
  }
  const chooseType = (name: string) =>
    userEvent.selectOptions(screen.getByLabelText('Cost type'), name)
  const saveCost = () => userEvent.click(screen.getByRole('button', { name: 'Save cost' }))

  beforeEach(() => {
    cycles = [beans]
  })

  it('shows each cost with its date, amount and details', async () => {
    expenses = [
      labour,
      {
        ...labour,
        id: 3,
        category: 'FERTILIZER',
        productName: 'Test fertilizer',
        description: null,
      },
    ]
    await openCosts()

    const items = await screen.findAllByRole('listitem')
    expect(items[0]).toHaveTextContent('LabourThu 10 Dec 2020Rs 2,500.50Test details')
    expect(items[1]).toHaveTextContent('FertilizerThu 10 Dec 2020Rs 2,500.50Test fertilizer')
  })

  it('says when there are no costs yet, and when they did not load', async () => {
    await openCosts()
    expect(await screen.findByText(/No costs saved yet/)).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Close' }))
    expenseStatus = 500
    await userEvent.click(screen.getByRole('button', { name: 'Costs' }))
    expect(await screen.findByText(/The costs could not be loaded/)).toBeInTheDocument()
  })

  it('saves a cost and empties the form', async () => {
    saveAnswer = () => json(201, labour)
    await openCosts()
    await chooseType('Labour')
    await userEvent.type(screen.getByLabelText('Amount in Rs'), '2500.50')
    await userEvent.type(screen.getByLabelText('Details (optional)'), 'Test details')
    await saveCost()

    expect(await screen.findByText('The cost is saved.')).toBeInTheDocument()
    expect(screen.getByLabelText('Amount in Rs')).toHaveValue('')
    expect(requests).toEqual([
      {
        method: 'POST',
        path: '/api/crops/crop-cycles/21/expenses',
        body: {
          category: 'LABOUR',
          expenseDate: todayInSriLanka(),
          amountLkr: 2500.5,
          description: 'Test details',
        },
      },
    ])
  })

  it('needs the type and a valid amount', async () => {
    await openCosts()
    await saveCost()
    expect(await screen.findByText('Choose the cost type.')).toBeInTheDocument()
    expect(screen.getByText('Enter the amount in Rs.')).toBeInTheDocument()

    await userEvent.type(screen.getByLabelText('Amount in Rs'), '0')
    expect(
      await screen.findByText('Enter an amount in Rs above 0, with up to 2 decimals.'),
    ).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it('warns that a fertilizer cost may already be saved', async () => {
    const text = 'If you saved this cost with the fertilizer, do not add it again.'
    await openCosts()
    expect(screen.queryByText(text)).not.toBeInTheDocument()
    await chooseType('Fertilizer')

    expect(screen.getByText(text)).toBeInTheDocument()
  })

  it.each([
    [409, 'This crop is finished, so no cost can be added.'],
    [500, 'The cost could not be saved. Check your internet connection and try again.'],
  ])('says why the cost was not saved (%i)', async (status, text) => {
    saveAnswer = () => json(status, { status })
    await openCosts()
    await chooseType('Seeds')
    await userEvent.type(screen.getByLabelText('Amount in Rs'), '100')
    await saveCost()

    expect(await screen.findByText(text)).toBeInTheDocument()
  })
})

describe('Actual harvest (ATC-022)', () => {
  const picking: Harvest = {
    id: 6,
    harvestDate: '2020-12-20',
    quantity: 450.5,
    unitId: 5,
    unit: { nameEn: 'Kilogram' },
    gradeId: 1,
    gradeCode: 'A',
    lossQuantity: 20,
    lossReason: 'Test rain',
    notes: 'Test picking',
  }
  const openHarvests = async () => {
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Harvest' }))
    await screen.findByRole('option', { name: 'Kilogram' })
  }
  const enterQuantity = async (quantity: string) => {
    await userEvent.type(screen.getByLabelText('Quantity harvested'), quantity)
    await userEvent.selectOptions(screen.getByLabelText('Unit'), 'Kilogram')
  }
  const saveHarvest = () => userEvent.click(screen.getByRole('button', { name: 'Save harvest' }))

  beforeEach(() => {
    cycles = [beans]
  })

  it('shows actual harvests apart from the expected one', async () => {
    harvests = [
      picking,
      {
        ...picking,
        id: 5,
        gradeCode: undefined,
        lossQuantity: undefined,
        lossReason: 'Test pests',
      },
      { id: 4, harvestDate: '2020-12-18', quantity: 100, unit: { nameEn: 'Piece' } },
    ]
    await openHarvests()

    const items = await screen.findAllByRole('listitem')
    expect(items[0]).toHaveTextContent(
      'Actual harvestSun 20 Dec 2020450.5 Kilogram · Grade ALost: 20 Kilogram · Test rainTest picking',
    )
    expect(items[1]).toHaveTextContent('450.5 KilogramLost: Test pests')
    expect(items[2]).toHaveTextContent('Actual harvestFri 18 Dec 2020100 Piece')
    expect(items[2]).not.toHaveTextContent('Lost')
    const expected = screen.getByText('Expected harvest (not actual)')
    expect(expected.parentElement).toHaveTextContent('1,250.5 Kilogram')
  })

  it('says when there is no harvest yet, and when they did not load', async () => {
    await openHarvests()
    expect(await screen.findByText(/No harvest saved yet/)).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Close' }))
    harvestStatus = 500
    await userEvent.click(screen.getByRole('button', { name: 'Harvest' }))
    expect(await screen.findByText(/The harvests could not be loaded/)).toBeInTheDocument()
  })

  it('saves a harvest with every detail and empties the form', async () => {
    saveAnswer = () => json(201, picking)
    await openHarvests()
    await enterQuantity('450.5')
    await userEvent.selectOptions(
      screen.getByLabelText('Quality grade (optional)'),
      await screen.findByRole('option', { name: 'B · Test description' }),
    )
    await userEvent.type(screen.getByLabelText('Quantity lost (optional)'), '20')
    await userEvent.type(screen.getByLabelText('Reason for the loss (optional)'), 'Test rain')
    await userEvent.type(screen.getByLabelText('Notes (optional)'), 'Test picking')
    await saveHarvest()

    expect(await screen.findByText('The harvest is saved.')).toBeInTheDocument()
    expect(screen.getByLabelText('Quantity harvested')).toHaveValue('')
    expect(requests).toEqual([
      {
        method: 'POST',
        path: '/api/crops/crop-cycles/21/harvests',
        body: {
          harvestDate: todayInSriLanka(),
          quantity: 450.5,
          unitId: 5,
          gradeId: 2,
          lossQuantity: 20,
          lossReason: 'Test rain',
          notes: 'Test picking',
        },
      },
    ])
  })

  it('sends nothing for what was left empty, also when the grades did not load', async () => {
    gradeStatus = 500
    await openHarvests()
    expect(
      await screen.findByText('The list could not be loaded. Reload the page.'),
    ).toBeInTheDocument()
    await enterQuantity('100')
    await saveHarvest()

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(requests[0]?.body).toMatchObject({
      gradeId: null,
      lossQuantity: null,
      lossReason: null,
      notes: null,
    })
  })

  it('offers weights and pieces, and refuses a loss above the harvest', async () => {
    await openHarvests()
    expect(screen.getByRole('option', { name: 'Piece' })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: 'Litre' })).not.toBeInTheDocument()

    await enterQuantity('100')
    await userEvent.type(screen.getByLabelText('Quantity lost (optional)'), '101')
    await saveHarvest()

    expect(
      await screen.findByText(
        'The loss cannot be more than the quantity harvested. Check both numbers.',
      ),
    ).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it.each([
    [409, 'This crop is finished, so no harvest can be added.'],
    [500, 'The harvest could not be saved. Check your internet connection and try again.'],
  ])('says why the harvest was not saved (%i)', async (status, text) => {
    saveAnswer = () => json(status, { status })
    await openHarvests()
    await enterQuantity('100')
    await saveHarvest()

    expect(await screen.findByText(text)).toBeInTheDocument()
  })
})
