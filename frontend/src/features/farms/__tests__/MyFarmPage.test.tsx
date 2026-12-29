import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import type { Farm, FarmFormOptions, Plot, PlotChange } from '../api/queries'
import { MyFarmPage } from '../pages/MyFarmPage'
import { accessibilityProblems } from '../../../test/axe'
import { comeBack } from '../../../test/comeBack'

// Made-up farms and plots only (docs/rules/README.md)
const formOptions: FarmFormOptions = {
  districts: [
    { id: 4, nameEn: 'Kandy', nameSi: 'මහනුවර' },
    { id: 7, nameEn: 'Galle', nameSi: 'ගාල්ල' },
  ],
  areaUnits: [
    { code: 'ACRE', nameEn: 'Acre', nameSi: 'අක්කර', toSquareMetres: 4046.86 },
    { code: 'PERCH', nameEn: 'Perch', nameSi: 'පර්චස්', toSquareMetres: 25.292875 },
  ],
}

const hillFarm: Farm = {
  id: 1,
  name: 'Hill Farm',
  districtId: 4,
  village: 'Test Village',
  plotCount: 1,
}

const northField: Plot = {
  id: 11,
  farmId: 1,
  name: 'North Field',
  areaValue: 2.5,
  areaUnitCode: 'ACRE',
  areaSqM: 10117.15,
}

function json(status: number, body?: unknown): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
  })
}

type Request = { method: string; path: string; body: unknown }

let farms: Farm[]
let plots: Plot[]
/** The history of plot 11 (ATC-015); undefined makes the server fail */
let history: PlotChange[] | undefined
let requests: Request[]
/** Every address asked for with GET */
let reads: string[]
/** The answer to the next change (POST, PUT, DELETE); a success when not set */
let changeAnswer: (() => Response) | undefined
/** When set, the farm and plot lists fail with this status */
let listStatus: number | undefined
/** When set, the plot list answers only after this promise ends (a slow plot list) */
let plotsWait: Promise<void> | undefined

beforeEach(() => {
  farms = []
  plots = []
  history = []
  requests = []
  reads = []
  changeAnswer = undefined
  listStatus = undefined
  plotsWait = undefined
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    const address = String(path)
    if (method === 'GET') {
      reads.push(address)
      if (address === '/api/farms/form-options') return json(200, formOptions)
      if (listStatus && /\/(farms|plots)$/.test(address)) {
        return json(listStatus, { status: listStatus })
      }
      if (address === '/api/farms/farms') return json(200, farms)
      if (address === '/api/farms/plots') {
        await plotsWait
        return json(200, plots)
      }
      if (address === '/api/farms/plots/11/changes') {
        return history ? json(200, history) : json(500, { status: 500, code: 'INTERNAL_ERROR' })
      }
      return json(404, { status: 404, code: 'NOT_FOUND' })
    }
    requests.push({
      method,
      path: address,
      body: typeof init?.body === 'string' ? JSON.parse(init.body) : undefined,
    })
    if (changeAnswer) return changeAnswer()
    return method === 'DELETE' ? json(204) : json(method === 'POST' ? 201 : 200, {})
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: '/farm', element: <MyFarmPage /> }], {
    initialEntries: ['/farm'],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

/** The card under a heading, so a test looks only inside one farm or form */
function card(title: string): HTMLElement {
  const section = screen.getByRole('heading', { name: title }).closest('section')
  if (!section) {
    throw new Error(`No card called ${title}`)
  }
  return section
}

describe('My farm page', () => {
  it('invites a farmer without farms to add the first one', async () => {
    renderPage()

    expect(await screen.findByText('No farms yet')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Add a farm' })).toBeInTheDocument()
  })

  it('links to what the crops cost once there is a plot', async () => {
    farms = [hillFarm]
    plots = [northField]
    renderPage()

    expect(await screen.findByRole('link', { name: 'Crop costs' })).toHaveAttribute(
      'href',
      '/farm/costs',
    )
  })

  it('links to the income, also before there is a farm', async () => {
    renderPage()

    expect(await screen.findByRole('link', { name: 'My income' })).toHaveAttribute(
      'href',
      '/farm/income',
    )
  })

  it('shows each farm with its district, village and plots', async () => {
    farms = [hillFarm]
    plots = [northField]
    renderPage()

    const farm = await screen.findByRole('heading', { name: 'Hill Farm' })
    const section = farm.closest('section') as HTMLElement
    expect(within(section).getByText('Kandy · Test Village · 1 plot')).toBeInTheDocument()
    expect(within(section).getByText('North Field')).toBeInTheDocument()
    expect(within(section).getByText('2.5 Acre')).toBeInTheDocument()
    expect(within(section).getByText('10,117.15 m²')).toBeInTheDocument()
    expect(await accessibilityProblems()).toEqual([])
  })

  it('shows the names in Sinhala when the screen is in Sinhala', async () => {
    usePreferencesStore.setState({ language: 'si' })
    farms = [hillFarm]
    plots = [northField]
    renderPage()

    expect(await screen.findByText('අක්කර 2.5')).toBeInTheDocument()
    expect(screen.getByText(/මහනුවර/)).toBeInTheDocument()
  })

  it('does not offer a deactivated district or unit, but old records keep their names', async () => {
    formOptions.districts?.push({ id: 9, nameEn: 'Hambantota', nameSi: 'හම්බන්තොට', active: false })
    formOptions.areaUnits?.push({
      code: 'HECTARE',
      nameEn: 'Hectare',
      nameSi: 'හෙක්ටයාර',
      active: false,
    })
    try {
      farms = [{ ...hillFarm, districtId: 9 }]
      plots = [{ ...northField, areaUnitCode: 'HECTARE' }]
      renderPage()

      const section = (await screen.findByRole('heading', { name: 'Hill Farm' })).closest(
        'section',
      ) as HTMLElement
      expect(within(section).getByText(/Hambantota/)).toBeInTheDocument()
      expect(within(section).getByText('2.5 Hectare')).toBeInTheDocument()

      await userEvent.click(screen.getByRole('button', { name: 'Add a farm' }))
      const form = card('New farm')
      await waitFor(() => expect(within(form).getByLabelText('District')).toBeEnabled())
      expect(within(form).queryByRole('option', { name: 'Hambantota' })).not.toBeInTheDocument()
      expect(within(form).getByRole('option', { name: 'Kandy' })).toBeInTheDocument()
    } finally {
      formOptions.districts?.pop()
      formOptions.areaUnits?.pop()
    }
  })

  it('checks the farm form before sending anything', async () => {
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Add a farm' }))
    const form = card('New farm')
    await waitFor(() => expect(within(form).getByLabelText('District')).toBeEnabled())

    await userEvent.click(within(form).getByRole('button', { name: 'Save farm' }))

    expect(await within(form).findByText('Enter a name.')).toBeInTheDocument()
    expect(within(form).getByText('Choose the district.')).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it('adds a farm with the values the server expects', async () => {
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Add a farm' }))
    const form = card('New farm')
    await waitFor(() => expect(within(form).getByLabelText('District')).toBeEnabled())

    await userEvent.type(within(form).getByLabelText('Farm name'), '  Hill Farm ')
    await userEvent.selectOptions(within(form).getByLabelText('District'), 'Kandy')
    await userEvent.click(within(form).getByRole('button', { name: 'Save farm' }))

    await waitFor(() =>
      expect(requests).toEqual([
        {
          method: 'POST',
          path: '/api/farms/farms',
          body: { name: 'Hill Farm', districtId: 4, village: null },
        },
      ]),
    )
    await waitFor(() => expect(screen.queryByRole('heading', { name: 'New farm' })).toBeNull())
  })

  it('closes the form when the plot list loads after the farm list', async () => {
    let plotsLoaded = () => {}
    changeAnswer = () => {
      farms = [hillFarm]
      plotsWait = new Promise((done) => {
        plotsLoaded = done
      })
      return json(201, hillFarm)
    }
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Add a farm' }))
    const form = card('New farm')
    await waitFor(() => expect(within(form).getByLabelText('District')).toBeEnabled())

    await userEvent.type(within(form).getByLabelText('Farm name'), 'Hill Farm')
    await userEvent.selectOptions(within(form).getByLabelText('District'), 'Kandy')
    await userEvent.click(within(form).getByRole('button', { name: 'Save farm' }))

    // The farm list has the new farm, but the plot list is still loading
    expect(await screen.findByRole('heading', { name: 'Hill Farm' })).toBeInTheDocument()
    plotsLoaded()

    await waitFor(() => expect(screen.queryByRole('heading', { name: 'New farm' })).toBeNull())
    expect(screen.getByRole('heading', { name: 'Hill Farm' })).toBeInTheDocument()
  })

  it('marks the name when the farmer already has a farm called that', async () => {
    farms = [hillFarm]
    changeAnswer = () => json(409, { status: 409, code: 'CONFLICT', detail: 'Name taken' })
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Add a farm' }))
    const form = card('New farm')
    await waitFor(() => expect(within(form).getByLabelText('District')).toBeEnabled())

    await userEvent.type(within(form).getByLabelText('Farm name'), 'hill farm')
    await userEvent.selectOptions(within(form).getByLabelText('District'), 'Kandy')
    await userEvent.click(within(form).getByRole('button', { name: 'Save farm' }))

    expect(
      await within(form).findByText('You already have a farm with this name. Use another name.'),
    ).toBeInTheDocument()
  })

  it('adds a plot to a farm, with the area as a number', async () => {
    farms = [hillFarm]
    renderPage()
    const farm = (await screen.findByRole('heading', { name: 'Hill Farm' })).closest(
      'section',
    ) as HTMLElement
    await userEvent.click(within(farm).getByRole('button', { name: 'Add a plot' }))
    const form = card('New plot')
    await waitFor(() => expect(within(form).getByLabelText('Unit')).toBeEnabled())

    await userEvent.type(within(form).getByLabelText('Plot name'), 'Home Garden')
    await userEvent.type(within(form).getByLabelText('Area'), '20')
    await userEvent.selectOptions(within(form).getByLabelText('Unit'), 'Perch')
    await userEvent.click(within(form).getByRole('button', { name: 'Save plot' }))

    await waitFor(() =>
      expect(requests).toEqual([
        {
          method: 'POST',
          path: '/api/farms/plots',
          body: { farmId: 1, name: 'Home Garden', areaValue: 20, areaUnitCode: 'PERCH' },
        },
      ]),
    )
  })

  /** Opens the form of a new plot, with a name and an area already filled in */
  async function openNewPlot() {
    farms = [hillFarm]
    renderPage()
    const farm = await screen.findByRole('heading', { name: 'Hill Farm' })
    const section = farm.closest('section') as HTMLElement
    await userEvent.click(within(section).getByRole('button', { name: 'Add a plot' }))
    const form = card('New plot')
    await waitFor(() => expect(within(form).getByLabelText('Unit')).toBeEnabled())
    await userEvent.type(within(form).getByLabelText('Plot name'), 'North')
    await userEvent.type(within(form).getByLabelText('Area'), '1')
    return form
  }

  it('keeps an open form with everything typed when a reload fails (ATC-103)', async () => {
    const form = await openNewPlot()

    listStatus = 503
    comeBack()

    expect(await screen.findByText('This may be out of date')).toBeInTheDocument()
    expect(within(form).getByLabelText('Plot name')).toHaveValue('North')
    expect(form).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Hill Farm' })).toBeInTheDocument()

    listStatus = undefined
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
    await waitFor(() =>
      expect(screen.queryByText('This may be out of date')).not.toBeInTheDocument(),
    )
    // Saved without a location, as when the map cannot be shown
    await userEvent.click(within(form).getByRole('button', { name: 'Save plot' }))
    await waitFor(() => expect(requests).toHaveLength(1))
    expect(requests[0].body).toEqual({
      farmId: 1,
      name: 'North',
      areaValue: 1,
      areaUnitCode: expect.any(String) as string,
    })
  })

  it('takes the farms away when the user is signed out meanwhile', async () => {
    farms = [hillFarm]
    renderPage()
    await screen.findByRole('heading', { name: 'Hill Farm' })

    listStatus = 401
    comeBack()

    await waitFor(() =>
      expect(screen.queryByRole('heading', { name: 'Hill Farm' })).not.toBeInTheDocument(),
    )
    expect(screen.queryByText('This may be out of date')).not.toBeInTheDocument()
  })

  it('saves the place that was typed, and shows the pin there', async () => {
    const form = await openNewPlot()

    await userEvent.type(within(form).getByLabelText('Latitude'), '7.2917')
    expect(form.querySelector('.leaflet-marker-icon')).toBeNull()
    await userEvent.type(within(form).getByLabelText('Longitude'), '80.6417')
    expect(form.querySelector('.leaflet-marker-icon')).not.toBeNull()
    await userEvent.click(within(form).getByRole('button', { name: 'Save plot' }))

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(requests[0].body).toMatchObject({ location: { latitude: 7.2917, longitude: 80.6417 } })
  })

  it('fills in the coordinates when the map is tapped', async () => {
    const form = await openNewPlot()

    fireEvent.click(within(form).getByRole('region', { name: /^Map to choose the place/ }))

    // jsdom has no layout, so a click lands near the middle of the map: the middle of Sri Lanka
    expect(Number((within(form).getByLabelText('Latitude') as HTMLInputElement).value)).toBeCloseTo(
      7.87,
      1,
    )
    await userEvent.click(within(form).getByRole('button', { name: 'Remove the place' }))
    expect(within(form).getByLabelText('Latitude')).toHaveValue('')
  })

  it('shows no error after the place is removed', async () => {
    const form = await openNewPlot()
    fireEvent.click(within(form).getByRole('region', { name: /^Map to choose the place/ }))

    await userEvent.click(within(form).getByRole('button', { name: 'Remove the place' }))

    expect(within(form).getByLabelText('Latitude')).toHaveValue('')
    expect(within(form).getByLabelText('Longitude')).toHaveValue('')
    await waitFor(() =>
      expect(within(form).queryByText('Enter both numbers, or leave both empty.')).toBeNull(),
    )
  })

  it('asks for the other coordinate when only one is typed', async () => {
    const form = await openNewPlot()

    await userEvent.type(within(form).getByLabelText('Latitude'), '7.2917')
    await userEvent.click(within(form).getByRole('button', { name: 'Save plot' }))

    expect(
      await within(form).findByText('Enter both numbers, or leave both empty.'),
    ).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it('keeps the saved place when only the name is changed', async () => {
    farms = [hillFarm]
    plots = [{ ...northField, location: { latitude: 7.2917, longitude: 80.6417 } }]
    renderPage()
    expect(await screen.findByText('Place saved. Only you can see it.')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Edit' }))
    const form = card('Edit plot')
    await waitFor(() => expect(within(form).getByLabelText('Unit')).toBeEnabled())
    await userEvent.type(within(form).getByLabelText('Plot name'), ' 2')
    await userEvent.click(within(form).getByRole('button', { name: 'Save plot' }))

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(requests[0]).toMatchObject({
      method: 'PUT',
      body: { name: 'North Field 2', location: { latitude: 7.2917, longitude: 80.6417 } },
    })
  })

  it('calculates the area from a length and a width', async () => {
    const form = await openNewPlot()
    await userEvent.selectOptions(
      within(form).getByLabelText('How to give the area'),
      'From length and width',
    )
    expect(within(form).queryByLabelText('Area')).not.toBeInTheDocument()

    await userEvent.type(within(form).getByLabelText('Length'), '30')
    await userEvent.type(within(form).getByLabelText('Width'), '20')
    expect(within(form).getByText('Estimated area: 0.148 Acre')).toBeInTheDocument()
    await userEvent.selectOptions(within(form).getByLabelText('Length and width in'), 'Feet')
    expect(within(form).getByText('Estimated area: 0.014 Acre')).toBeInTheDocument()
    await userEvent.click(within(form).getByRole('button', { name: 'Save plot' }))

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(requests[0].body).toEqual({
      farmId: 1,
      name: 'North',
      measurements: { length: 30, width: 20, unit: 'FOOT' },
      areaUnitCode: 'ACRE',
    })
  })

  it('refuses a length or width that is zero, negative or not a number', async () => {
    const form = await openNewPlot()
    await userEvent.selectOptions(
      within(form).getByLabelText('How to give the area'),
      'From length and width',
    )

    await userEvent.type(within(form).getByLabelText('Length'), '0')
    await userEvent.type(within(form).getByLabelText('Width'), '-20')
    await userEvent.click(within(form).getByRole('button', { name: 'Save plot' }))

    expect(
      await within(form).findAllByText('Enter a number above 0, for example 30.'),
    ).toHaveLength(2)
    expect(requests).toEqual([])
  })

  it('asks for another unit when the calculated area does not fit it', async () => {
    changeAnswer = () =>
      json(400, { status: 400, code: 'VALIDATION_FAILED', errors: [{ field: 'areaUnitCode' }] })
    const form = await openNewPlot()
    await userEvent.selectOptions(
      within(form).getByLabelText('How to give the area'),
      'From length and width',
    )
    await userEvent.type(within(form).getByLabelText('Length'), '1')
    await userEvent.type(within(form).getByLabelText('Width'), '1')
    await userEvent.click(within(form).getByRole('button', { name: 'Save plot' }))

    expect(
      await within(form).findByText(/too small or too large for this unit/),
    ).toBeInTheDocument()
  })

  it('shows every area in the unit the farmer chooses, and keeps what was entered', async () => {
    farms = [hillFarm]
    plots = [northField]
    renderPage()
    await screen.findByText('2.5 Acre')

    await userEvent.selectOptions(screen.getByLabelText('Show areas in'), 'Perch')

    expect(screen.getByText('400 Perch')).toBeInTheDocument()
    expect(screen.getByText('You entered 2.5 Acre')).toBeInTheDocument()
    expect(usePreferencesStore.getState().areaUnit).toBe('PERCH')

    await userEvent.selectOptions(screen.getByLabelText('Show areas in'), 'As entered')
    expect(screen.getByText('2.5 Acre')).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it('saves the soil, watering and water source that were chosen', async () => {
    const form = await openNewPlot()

    await userEvent.selectOptions(within(form).getByLabelText('Soil type'), 'Red earth')
    await userEvent.selectOptions(within(form).getByLabelText('Where the water comes from'), 'Well')
    await userEvent.click(within(form).getByRole('button', { name: 'Save plot' }))

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(requests[0].body).toMatchObject({
      conditions: { soilType: 'RED_EARTH', waterSource: 'WELL' },
    })
    // "Not sure" is not sent as a value
    expect((requests[0].body as { conditions: object }).conditions).not.toHaveProperty('irrigation')
  })

  it('shows the soil and water of a plot, and clears them when the farmer is not sure', async () => {
    farms = [hillFarm]
    plots = [
      {
        ...northField,
        conditions: { soilType: 'LOAMY', irrigation: 'DRIP', waterSource: 'TANK' },
      },
    ]
    renderPage()

    expect(await screen.findByText('Soil: Loamy')).toBeInTheDocument()
    expect(screen.getByText('Watering: Drip')).toBeInTheDocument()
    expect(screen.getByText('Water from: Tank (wewa)')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Edit' }))
    const form = card('Edit plot')
    expect(within(form).getByLabelText('Soil type')).toHaveValue('LOAMY')
    expect(within(form).getByLabelText('How the plot is watered')).toHaveValue('DRIP')
    for (const label of ['Soil type', 'How the plot is watered', 'Where the water comes from']) {
      await userEvent.selectOptions(within(form).getByLabelText(label), 'Not sure')
    }
    await userEvent.click(within(form).getByRole('button', { name: 'Save plot' }))

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(requests[0]).toMatchObject({ method: 'PUT', path: '/api/farms/plots/11' })
    expect(requests[0].body).not.toHaveProperty('conditions')
  })

  it('shows no soil or water line for a plot without them', async () => {
    farms = [hillFarm]
    plots = [northField]
    renderPage()

    expect(await screen.findByText('North Field')).toBeInTheDocument()
    expect(screen.queryByText(/^Soil:/)).not.toBeInTheDocument()
    expect(screen.queryByText(/^Water from:/)).not.toBeInTheDocument()
  })

  it('shows how the area of each plot was found', async () => {
    farms = [hillFarm]
    plots = [
      northField,
      {
        ...northField,
        id: 12,
        name: 'South Field',
        areaMethod: 'LENGTH_WIDTH',
        measurements: { length: 100, width: 50, unit: 'FOOT' },
      },
    ]
    renderPage()

    expect(await screen.findByText('Area entered by you')).toBeInTheDocument()
    expect(screen.getByText('Estimated area, from 100 × 50 ft')).toBeInTheDocument()

    await userEvent.click(screen.getAllByRole('button', { name: 'Edit' })[1])
    const form = card('Edit plot')
    expect(within(form).getByLabelText('Length')).toHaveValue('100')
    expect(within(form).getByLabelText('Length and width in')).toHaveValue('FOOT')
  })

  it('says how to fix an area that is not a number or has too many decimals', async () => {
    farms = [hillFarm]
    renderPage()
    const farm = (await screen.findByRole('heading', { name: 'Hill Farm' })).closest(
      'section',
    ) as HTMLElement
    await userEvent.click(within(farm).getByRole('button', { name: 'Add a plot' }))
    const form = card('New plot')
    await userEvent.type(within(form).getByLabelText('Plot name'), 'North')

    await userEvent.type(within(form).getByLabelText('Area'), 'two')
    await userEvent.click(within(form).getByRole('button', { name: 'Save plot' }))
    expect(
      await within(form).findByText('Enter the area as a number, for example 2.5.'),
    ).toBeInTheDocument()

    await userEvent.clear(within(form).getByLabelText('Area'))
    await userEvent.type(within(form).getByLabelText('Area'), '1.2345')
    await userEvent.click(within(form).getByRole('button', { name: 'Save plot' }))
    expect(await within(form).findByText('Use at most 3 decimals.')).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it('asks before removing a plot, then removes it', async () => {
    farms = [hillFarm]
    plots = [northField]
    renderPage()
    const farm = (await screen.findByRole('heading', { name: 'Hill Farm' })).closest(
      'section',
    ) as HTMLElement

    await userEvent.click(within(farm).getByRole('button', { name: 'Remove' }))
    expect(within(farm).getByText(/Remove the plot “North Field”\?/)).toBeInTheDocument()
    expect(requests).toEqual([])

    await userEvent.click(within(farm).getByRole('button', { name: 'Yes, remove' }))
    await waitFor(() =>
      expect(requests).toEqual([
        { method: 'DELETE', path: '/api/farms/plots/11', body: undefined },
      ]),
    )
  })

  describe('plot history', () => {
    // 10:30 am and 9:00 am in Sri Lanka
    const lastSave = '2026-12-20T05:00:00Z'
    const firstSave = '2026-12-18T03:30:00Z'

    it('shows each save with its changes in words, newest first', async () => {
      farms = [hillFarm]
      plots = [northField]
      history = [
        {
          changedAt: lastSave,
          kind: 'CHANGED',
          field: 'NAME',
          oldValue: 'North',
          newValue: 'North Field',
        },
        {
          changedAt: lastSave,
          kind: 'CHANGED',
          field: 'AREA',
          oldValue: '400 PERCH',
          newValue: '2.5 ACRE',
        },
        {
          changedAt: lastSave,
          kind: 'CHANGED',
          field: 'SOIL_TYPE',
          oldValue: null,
          newValue: 'CLAY',
        },
        { changedAt: firstSave, kind: 'ADDED', field: null, oldValue: null, newValue: null },
      ]
      renderPage()

      const button = await screen.findByRole('button', { name: 'History' })
      expect(button).toHaveAttribute('aria-expanded', 'false')
      await userEvent.click(button)

      const panel = await screen.findByRole('region', { name: 'Changes to North Field' })
      const saves = within(panel).getAllByRole('time')
      expect(saves.map((time) => time.getAttribute('dateTime'))).toEqual([lastSave, firstSave])
      expect(saves[0]).toHaveTextContent('20 Dec')
      expect(saves[0]).toHaveTextContent('10:30 am')
      expect(within(panel).getByText('Name: North → North Field')).toBeInTheDocument()
      expect(within(panel).getByText('Area: 400 Perch → 2.5 Acre')).toBeInTheDocument()
      expect(within(panel).getByText('Soil: Not sure → Clay')).toBeInTheDocument()
      expect(within(panel).getByText('Plot added')).toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'Hide history' })).toHaveAttribute(
        'aria-expanded',
        'true',
      )
    })

    it('says the place was saved, moved or removed, and nothing more', async () => {
      farms = [hillFarm]
      plots = [northField]
      history = [
        {
          changedAt: lastSave,
          kind: 'CHANGED',
          field: 'LOCATION',
          oldValue: 'SET',
          newValue: null,
        },
        {
          changedAt: '2026-12-19T05:00:00Z',
          kind: 'CHANGED',
          field: 'LOCATION',
          oldValue: 'SET',
          newValue: 'SET',
        },
        {
          changedAt: firstSave,
          kind: 'CHANGED',
          field: 'LOCATION',
          oldValue: null,
          newValue: 'SET',
        },
      ]
      renderPage()

      await userEvent.click(await screen.findByRole('button', { name: 'History' }))

      const panel = await screen.findByRole('region', { name: 'Changes to North Field' })
      expect(within(panel).getByText('Place removed')).toBeInTheDocument()
      expect(within(panel).getByText('Place moved')).toBeInTheDocument()
      expect(within(panel).getByText('Place saved')).toBeInTheDocument()
      expect(within(panel).getByText(/never shows where the plot is/)).toBeInTheDocument()
    })

    it('says when there are no changes yet', async () => {
      farms = [hillFarm]
      plots = [northField]
      renderPage()

      await userEvent.click(await screen.findByRole('button', { name: 'History' }))

      expect(await screen.findByText('No changes yet.')).toBeInTheDocument()
    })

    it('offers to try again when the history cannot be loaded', async () => {
      farms = [hillFarm]
      plots = [northField]
      history = undefined
      renderPage()

      await userEvent.click(await screen.findByRole('button', { name: 'History' }))
      expect(await screen.findByText(/The history could not be loaded/)).toBeInTheDocument()

      history = [
        { changedAt: firstSave, kind: 'ADDED', field: null, oldValue: null, newValue: null },
      ]
      await userEvent.click(screen.getByRole('button', { name: 'Try again' }))

      expect(await screen.findByText('Plot added')).toBeInTheDocument()
    })

    it('closes again, and the plot list does not ask for any history', async () => {
      farms = [hillFarm]
      plots = [northField]
      renderPage()

      const button = await screen.findByRole('button', { name: 'History' })
      expect(reads.filter((path) => path.endsWith('/changes'))).toEqual([])
      await userEvent.click(button)
      await screen.findByRole('region', { name: 'Changes to North Field' })
      await userEvent.click(screen.getByRole('button', { name: 'Hide history' }))

      expect(
        screen.queryByRole('region', { name: 'Changes to North Field' }),
      ).not.toBeInTheDocument()
    })
  })

  it('tells someone who is not signed in as a farmer to sign in', async () => {
    vi.stubGlobal('fetch', async () => json(401, { status: 401, code: 'UNAUTHORIZED' }))
    renderPage()

    expect(await screen.findByText('Sign in as a farmer')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Add a farm' })).not.toBeInTheDocument()
  })
})

describe('My farm without a mouse, and when the server refuses (ATC-105)', () => {
  const formOf = (title: string) => within(card(title))

  beforeEach(() => {
    farms = [hillFarm]
    plots = [northField]
  })

  it('leads to every page about the farm', async () => {
    renderPage()
    const links = within(await screen.findByRole('navigation', { name: 'Pages about my farm' }))
    expect(links.getAllByRole('link').map((link) => link.textContent)).toEqual([
      'My crops',
      'Farm calendar',
      'Reminders',
      'Crop costs',
      'My income',
    ])
  })

  it('leaves out crops and costs before there is a plot', async () => {
    plots = []
    renderPage()
    const links = within(await screen.findByRole('navigation', { name: 'Pages about my farm' }))
    expect(links.getAllByRole('link').map((link) => link.textContent)).toEqual([
      'Farm calendar',
      'Reminders',
      'My income',
    ])
  })

  it('moves to the form that opens, and back when it closes', async () => {
    renderPage()
    const inPart = (part: HTMLElement) => part.contains(document.activeElement)

    await userEvent.click(await screen.findByRole('button', { name: 'Add a farm' }))
    expect(document.body).not.toHaveFocus()
    await userEvent.click(formOf('New farm').getByRole('button', { name: 'Cancel' }))

    await userEvent.click(screen.getByRole('button', { name: 'Edit farm' }))
    const farmForm = card('Edit farm')
    expect(farmForm.parentElement).toHaveFocus()
    // The next Tab reaches the first field of the form
    await userEvent.tab()
    expect(within(farmForm).getByLabelText('Farm name')).toHaveFocus()
    await userEvent.click(within(farmForm).getByRole('button', { name: 'Cancel' }))
    expect(card('Hill Farm').parentElement).toHaveFocus()

    await userEvent.click(screen.getByRole('button', { name: 'Remove' }))
    expect(document.body).not.toHaveFocus()
    expect(inPart(card('Hill Farm'))).toBe(true)
    expect(document.activeElement).toHaveTextContent('Remove the plot “North Field”?')
    await userEvent.click(screen.getByRole('button', { name: 'Keep it' }))
    expect(document.activeElement).toContainElement(screen.getByRole('button', { name: 'Remove' }))
    expect(requests).toEqual([])
  })

  it('stays in the farm after a plot is removed', async () => {
    changeAnswer = () => {
      plots = []
      return json(204)
    }
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Remove' }))
    await userEvent.click(screen.getByRole('button', { name: 'Yes, remove' }))

    await waitFor(() => expect(screen.queryByText('North Field')).not.toBeInTheDocument())
    expect(card('Hill Farm')).toContainElement(document.activeElement as HTMLElement)
  })

  it('keeps the plot and says so when removing fails', async () => {
    changeAnswer = () => json(500, { status: 500 })
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Remove' }))
    await userEvent.click(screen.getByRole('button', { name: 'Yes, remove' }))

    expect(await screen.findByRole('alert')).toBeVisible()
    expect(screen.getByText('North Field')).toBeVisible()
    expect(screen.getByRole('button', { name: 'Yes, remove' })).toBeEnabled()
  })

  it('saves a changed farm', async () => {
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Edit farm' }))
    await userEvent.clear(screen.getByLabelText(/village/i))
    await userEvent.click(formOf('Edit farm').getByRole('button', { name: 'Save farm' }))

    await screen.findByRole('heading', { name: 'Hill Farm' })
    expect(requests).toEqual([
      {
        method: 'PUT',
        path: '/api/farms/farms/1',
        body: { name: 'Hill Farm', districtId: 4, village: null },
      },
    ])
  })

  it('marks the district when the server refuses it, and goes there', async () => {
    changeAnswer = () => json(400, { code: 'VALIDATION_FAILED', errors: [{ field: 'districtId' }] })
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Edit farm' }))
    await userEvent.click(formOf('Edit farm').getByRole('button', { name: 'Save farm' }))

    const district = screen.getByLabelText('District')
    await waitFor(() => expect(district).toHaveAccessibleDescription(/./))
    expect(district).toBeInvalid()
    expect(district).toHaveFocus()
  })

  it.each([
    ['farm', 'Edit farm', 'Edit farm', 'Save farm'],
    ['plot', 'Edit', 'Edit plot', 'Save plot'],
  ])('keeps what was typed when the %s cannot be saved', async (_, edit, title, save) => {
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: edit }))
    const form = formOf(title)
    const name = form.getAllByRole('textbox')[0] as HTMLElement
    await userEvent.clear(name)
    await userEvent.type(name, 'Typed name')

    changeAnswer = () => json(500, { status: 500 })
    await userEvent.click(form.getByRole('button', { name: save }))
    expect(await form.findByRole('alert')).toBeVisible()
    expect(name).toHaveValue('Typed name')

    // Removed on another device meanwhile
    changeAnswer = () => json(404, { status: 404, code: 'NOT_FOUND' })
    await userEvent.click(form.getByRole('button', { name: save }))
    await waitFor(() => expect(form.getByRole('alert')).toHaveTextContent(/no longer|not found/i))
    expect(name).toHaveValue('Typed name')
    expect(await accessibilityProblems()).toEqual([])
  })

  it('loads the farms again after a problem', async () => {
    listStatus = 500
    renderPage()
    const again = await screen.findByRole('button', { name: 'Try again' })
    expect(await accessibilityProblems()).toEqual([])

    listStatus = undefined
    await userEvent.click(again)

    expect(await screen.findByRole('heading', { name: 'Hill Farm' })).toBeVisible()
  })
})
