import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import type { CropCycle, Plot } from '../api/queries'
import { MyCropsPage } from '../pages/MyCropsPage'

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
/** The answer to the next save; a success when not set */
let saveAnswer: (() => Response) | undefined
/** When set, both lists fail with this status */
let listStatus: number | undefined
let listsFailed: number

beforeEach(() => {
  cycles = []
  plots = [northField]
  varieties = [{ id: 31, cropId: 3, nameEn: 'Test green', active: true }]
  requests = []
  stageStatus = 200
  saveAnswer = undefined
  listStatus = undefined
  listsFailed = 0
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    const address = String(path)
    if (method !== 'GET') {
      requests.push({ method, path: address, body: JSON.parse(String(init?.body)) })
      return saveAnswer ? saveAnswer() : json(method === 'POST' ? 201 : 200, beans)
    }
    if (address === '/api/crops/crops') {
      return json(200, [{ id: 3, nameEn: 'Test beans', active: true }])
    }
    if (address === '/api/crops/crops/3/varieties') return json(200, varieties)
    if (address === '/api/shared/units') {
      return json(200, [{ id: 5, code: 'KG', kind: 'WEIGHT', nameEn: 'Kilogram' }])
    }
    if (address === '/api/crops/crop-cycles/21/stage-changes') {
      return json(stageStatus, [
        { stage: 'LAND_PREP', changedAt: '2020-11-20T05:00:00Z' },
        { stage: 'GROWING', changedAt: '2020-12-10T05:00:00Z' },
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
  const router = createMemoryRouter([{ path: '/farm/crops', element: <MyCropsPage /> }], {
    initialEntries: ['/farm/crops'],
  })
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

  it('shows a crop with its plot, stage, dates and planned quantity', async () => {
    cycles = [beans]
    renderPage()

    const heading = await screen.findByRole('heading', { name: 'Test beans' })
    const card = within(heading.closest('section') as HTMLElement)
    expect(card.getByText('North Field · Test green · Maha')).toBeInTheDocument()
    expect(card.getByText('Growing')).toBeInTheDocument()
    expect(card.getByText('Tue 1 Dec 2020')).toBeInTheDocument()
    expect(card.getByText('Mon 1 Mar 2021')).toBeInTheDocument()
    // Labelled as a plan, not a harvest
    expect(card.getByText('Planned quantity')).toBeInTheDocument()
    expect(card.getByText('1,250.5 Kilogram')).toBeInTheDocument()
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

  it('changes the plan with the saved values filled in, without plot and crop', async () => {
    cycles = [beans]
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Change plan' }))

    expect(await screen.findByLabelText('Variety (optional)')).toHaveValue('31')
    expect(screen.getByLabelText('Unit')).toHaveValue('5')
    expect(screen.getByLabelText('Season (optional)')).toHaveValue('MAHA')
    expect(screen.queryByLabelText('Plot')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Crop')).not.toBeInTheDocument()
    await userEvent.clear(screen.getByLabelText('Planned quantity (optional)'))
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
    [404, 'This crop or plot was not found. It may have been removed.'],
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

  it.each([
    ['COMPLETED', 'Completed'],
    ['ABANDONED', 'Stopped'],
  ] as const)('does not offer to change a finished crop (%s)', async (status, label) => {
    cycles = [{ ...beans, status, currentStage: 'COMPLETED' }]
    renderPage()

    expect(await screen.findByText(label)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Change plan' })).not.toBeInTheDocument()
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
      screen.getByText('This finishes the crop. You cannot change its plan or stage after that.'),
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

  it('shows only the dates for a finished crop', async () => {
    cycles = [{ ...beans, status: 'COMPLETED', currentStage: 'COMPLETED' }]
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Stage dates' }))

    expect(await screen.findAllByRole('listitem')).toHaveLength(2)
    expect(screen.queryByLabelText('New stage')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Close' }))
    expect(screen.queryByRole('listitem')).not.toBeInTheDocument()
  })

  it('says when the dates did not load', async () => {
    stageStatus = 500
    await openStages()

    expect(await screen.findByText(/The stage dates could not be loaded/)).toBeInTheDocument()
  })
})
