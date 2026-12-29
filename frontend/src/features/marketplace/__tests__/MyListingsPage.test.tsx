import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { todayInSriLanka } from '../../../lib/format'
import { usePreferencesStore } from '../../../stores/preferences'
import { comeBack } from '../../../test/comeBack'
import type { GrowingCrop, HarvestStock, Listing } from '../api/queries'
import { MyListingsPage } from '../pages/MyListingsPage'

// Made-up crops only (docs/rules/README.md)
const beans = { nameEn: 'Test beans', nameSi: 'පරීක්ෂණ බෝංචි' }
const kilogram = { nameEn: 'Kilogram', nameSi: 'කිලෝග්‍රෑම්' }

const harvested: Listing = {
  id: 1,
  listingKind: 'HARVESTED',
  crop: beans,
  variety: { nameEn: 'Test green' },
  gradeCode: 'A',
  quantityTotal: 1250.5,
  quantityAvailable: 1250.5,
  unit: kilogram,
  unitId: 5,
  readyDate: '2020-12-20',
  district: { nameEn: 'Kandy' },
  status: 'DRAFT',
  version: 3,
}
const planned: Listing = {
  id: 2,
  listingKind: 'PLANNED',
  crop: beans,
  quantityTotal: 300,
  unit: kilogram,
  unitId: 5,
  readyDate: '2021-03-01',
  district: { nameEn: 'Kandy' },
  status: 'DRAFT',
  version: 0,
}
const stock: HarvestStock = {
  harvestId: 6,
  crop: beans,
  variety: { nameEn: 'Test green' },
  gradeCode: 'A',
  harvestDate: '2020-12-20',
  available: 90.5,
  unitId: 5,
  unit: kilogram,
}
const growing: GrowingCrop = {
  cropCycleId: 21,
  plotName: 'North Field',
  crop: beans,
  expectedHarvestDate: '2099-03-01',
  plannedQuantity: 500,
  plannedUnitId: 5,
}

/** What is sent when the farmer adds nothing (ATC-055) */
const noOptions = { askingPricePerUnit: null, minOrderQuantity: null, deliveryOption: null }

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

let listings: Listing[]
let listStatus: number
let sources: { harvests: HarvestStock[]; crops: GrowingCrop[] }
let sourcesStatus: number
let saved: unknown[]
let saveStatus: number
let failedLoads: number
let changes: { method: string; path: string; body: unknown }[]
let changeStatus: number
let changeCode: string | undefined
let unitsStatus: number
let unitsAsked: number

beforeEach(() => {
  listings = []
  listStatus = 200
  sources = { harvests: [stock], crops: [growing] }
  sourcesStatus = 200
  saved = []
  saveStatus = 201
  failedLoads = 0
  changes = []
  changeStatus = 200
  changeCode = undefined
  unitsStatus = 200
  unitsAsked = 0
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const address = String(path)
    if (init?.method === 'POST' && address === '/api/marketplace/listings') {
      saved.push(JSON.parse(String(init.body)))
      if (saveStatus === 201) listings = [harvested]
      return json(saveStatus, saveStatus === 201 ? harvested : { status: saveStatus })
    }
    const id = /^\/api\/marketplace\/listings\/(\d+)/.exec(address)?.[1]
    if (id) {
      const body = JSON.parse(String(init?.body)) as {
        status?: Listing['status']
        quantity?: number
      }
      changes.push({ method: String(init?.method), path: address, body })
      if (changeStatus !== 200) {
        return json(changeStatus, { status: changeStatus, code: changeCode })
      }
      listings = listings.map((row) =>
        row.id === Number(id)
          ? {
              ...row,
              status: body.status ?? row.status,
              quantityTotal: body.quantity ?? row.quantityTotal,
              // Nothing is sold in these tests
              quantityAvailable: body.quantity ?? row.quantityAvailable,
              version: (row.version ?? 0) + 1,
            }
          : row,
      )
      return json(200, {})
    }
    if (listStatus === 503 && address.startsWith('/api/marketplace/')) failedLoads += 1
    if (address === '/api/marketplace/listings/mine') return json(listStatus, listings)
    if (address === '/api/marketplace/listings/sources') return json(sourcesStatus, sources)
    if (address === '/api/shared/units') {
      unitsAsked += 1
      if (unitsStatus !== 200) return json(unitsStatus, { status: unitsStatus })
      return json(200, [
        { id: 5, kind: 'WEIGHT', nameEn: 'Kilogram' },
        { id: 8, kind: 'VOLUME', nameEn: 'Litre' },
        { id: 9, kind: 'COUNT', nameEn: 'Piece' },
      ])
    }
    return json(404, { status: 404 })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: '/market/listings', element: <MyListingsPage /> }], {
    initialEntries: ['/market/listings'],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

const click = (name: string) => userEvent.click(screen.getByRole('button', { name }))

async function openForm() {
  renderPage()
  await userEvent.click(await screen.findByRole('button', { name: 'Create a listing' }))
  await screen.findByRole('group', { name: 'What do you want to list?' })
}

async function chooseHarvest() {
  await userEvent.selectOptions(screen.getByLabelText('Harvest'), '6')
}

async function choosePlanned() {
  await click('Expected, not harvested yet')
  await userEvent.selectOptions(screen.getByLabelText('Crop'), 'Test beans · North Field')
}

describe('My listings (ATC-054)', () => {
  it('shows my listings and marks the planned one as not harvested yet', async () => {
    listings = [harvested, planned]
    renderPage()

    const cards = (await screen.findAllByRole('heading', { name: 'Test beans' })).map((heading) =>
      within(heading.closest('section') as HTMLElement),
    )
    expect(cards[0].getByText('Harvested')).toBeInTheDocument()
    expect(cards[0].getByText('Test green · Grade A')).toBeInTheDocument()
    expect(cards[0].getByText('1,250.5 Kilogram')).toBeInTheDocument()
    expect(cards[0].getByText('Harvest date')).toBeInTheDocument()
    expect(cards[0].getByText('Sun 20 Dec 2020')).toBeInTheDocument()
    expect(cards[0].getByText('Kandy')).toBeInTheDocument()
    expect(cards[0].getByText('Draft')).toBeInTheDocument()

    expect(cards[1].getByText('Expected, not harvested yet')).toBeInTheDocument()
    expect(cards[1].getByText('Expected quantity')).toBeInTheDocument()
    expect(cards[1].getByText('Ready to collect from')).toBeInTheDocument()
  })

  it('lists a part of a harvest, then shows the draft and closes the form', async () => {
    await openForm()
    expect(
      screen.getByRole('option', { name: 'Test beans · Sun 20 Dec 2020 · Test green · Grade A' }),
    ).toBeInTheDocument()
    await chooseHarvest()
    expect(screen.getByText('90.5 Kilogram of this harvest is left to list.')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Quantity to sell (Kilogram)'), '40.5')
    await click('Save draft')

    expect(await screen.findByText('Draft')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save draft' })).not.toBeInTheDocument()
    expect(saved).toEqual([
      { listingKind: 'HARVESTED', harvestId: 6, quantity: 40.5, ...noOptions, photoIds: [] },
    ])
  })

  it('needs a harvest and a quantity that is still left', async () => {
    await openForm()
    await click('Save draft')
    expect(await screen.findByText('Choose the harvest.')).toBeInTheDocument()
    expect(screen.getByText('Enter the quantity.')).toBeInTheDocument()

    await chooseHarvest()
    await userEvent.type(screen.getByLabelText('Quantity to sell (Kilogram)'), '90.501')
    expect(
      await screen.findByText('This is more than what is left of the harvest. Lower the quantity.'),
    ).toBeInTheDocument()
    expect(saved).toEqual([])
  })

  it('starts a planned listing with the plan of the crop, which can be changed', async () => {
    await openForm()
    await choosePlanned()
    expect(screen.getByText(/The real quantity may be different/)).toBeInTheDocument()
    expect(screen.getByLabelText('Unit')).toHaveValue('5')
    expect(screen.queryByRole('option', { name: 'Litre' })).not.toBeInTheDocument()
    expect(screen.getByLabelText('Ready to collect from')).toHaveValue('2099-03-01')
    const quantity = screen.getByLabelText('Expected quantity')
    expect(quantity).toHaveValue('500')
    await userEvent.clear(quantity)
    await userEvent.type(quantity, '300')
    await click('Save draft')

    await waitFor(() => expect(saved).toHaveLength(1))
    expect(saved[0]).toEqual({
      listingKind: 'PLANNED',
      cropCycleId: 21,
      quantity: 300,
      unitId: 5,
      readyDate: '2099-03-01',
      ...noOptions,
      photoIds: [],
    })
  })

  it('refuses a planned listing with a date in the past', async () => {
    sources.crops = [{ ...growing, expectedHarvestDate: '2020-01-01' }]
    await openForm()
    await choosePlanned()
    await click('Save draft')

    expect(
      await screen.findByText('The date cannot be in the past. Choose today or later.'),
    ).toBeInTheDocument()
    const date = screen.getByLabelText('Ready to collect from')
    await userEvent.clear(date)
    await userEvent.type(date, todayInSriLanka())
    await click('Save draft')
    await waitFor(() => expect(saved).toHaveLength(1))
  })

  it('opens the planned form when there is no harvest left, and says why for each', async () => {
    sources = { harvests: [], crops: [growing] }
    await openForm()
    expect(screen.getByLabelText('Expected quantity')).toBeInTheDocument()
    await click('Harvested')
    expect(screen.getByText(/You have no harvest left to list/)).toBeInTheDocument()
    await click('Cancel')
    expect(await screen.findByText('No listings yet')).toBeInTheDocument()
  })

  it('says when there are no growing crops', async () => {
    sources = { harvests: [stock], crops: [] }
    await openForm()
    await click('Expected, not harvested yet')
    expect(screen.getByText(/You have no growing crops/)).toBeInTheDocument()
  })

  it.each([
    [400, 'The server did not accept the form. Check the fields and try again.'],
    [404, 'This harvest or crop was not found. It may be finished or removed.'],
    [409, 'Not enough of this harvest is left. Check the quantity and try again.'],
    [500, 'The listing could not be saved. Check your internet connection and try again.'],
  ])('says why it was not saved (%i)', async (status, text) => {
    saveStatus = status
    await openForm()
    await chooseHarvest()
    await userEvent.type(screen.getByLabelText('Quantity to sell (Kilogram)'), '10')
    await click('Save draft')

    expect(await screen.findByText(text)).toBeInTheDocument()
  })

  it('can try again when the harvests did not load', async () => {
    sourcesStatus = 500
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Create a listing' }))
    expect(await screen.findByText(/harvests and crops could not be loaded/)).toBeInTheDocument()

    sourcesStatus = 200
    await click('Try again')
    expect(await screen.findByLabelText('Harvest')).toBeInTheDocument()
  })

  it('says when the units did not load, asks once, and can try again', async () => {
    unitsStatus = 500
    await openForm()
    // A harvest is listed in its own unit, so this form does not need the units
    expect(screen.getByLabelText('Harvest')).toBeInTheDocument()
    await click('Expected, not harvested yet')
    expect(await screen.findByText(/The units could not be loaded/)).toBeInTheDocument()
    // Long enough for the old page to ask many times
    await new Promise((resolve) => setTimeout(resolve, 200))
    expect(unitsAsked).toBe(1)
    expect(screen.getByText(/The units could not be loaded/)).toBeInTheDocument()

    unitsStatus = 200
    await click('Try again')
    await userEvent.selectOptions(await screen.findByLabelText('Crop'), 'Test beans · North Field')
    expect(screen.getByLabelText('Unit')).toHaveValue('5')
  })

  it('keeps the open form when a save fails and nothing can load again', async () => {
    listings = [planned]
    await openForm()
    await chooseHarvest()
    await userEvent.type(screen.getByLabelText('Quantity to sell (Kilogram)'), '10')
    // The connection is lost: the save and every reload fail
    saveStatus = 503
    listStatus = 503
    sourcesStatus = 503
    failedLoads = 0
    await click('Save draft')

    expect(await screen.findByText(/The listing could not be saved/)).toBeInTheDocument()
    await waitFor(() => expect(failedLoads).toBe(2))
    expect(screen.getByLabelText('Quantity to sell (Kilogram)')).toHaveValue('10')
    expect(screen.queryByText('Your listings could not be loaded')).not.toBeInTheDocument()

    saveStatus = 201
    listStatus = 200
    sourcesStatus = 200
    await click('Save draft')
    expect(await screen.findByText('Harvested')).toBeInTheDocument()
    await waitFor(() =>
      expect(screen.queryByRole('button', { name: 'Save draft' })).not.toBeInTheDocument(),
    )
  })

  it('takes only whole numbers of pieces', async () => {
    sources.harvests = [{ ...stock, unitId: 9, unit: { nameEn: 'Piece' } }]
    await openForm()
    await chooseHarvest()
    await userEvent.type(screen.getByLabelText('Quantity to sell (Piece)'), '10.5')
    await click('Save draft')
    expect(
      await screen.findByText('Pieces must be a whole number, for example 12.'),
    ).toBeInTheDocument()

    await choosePlanned()
    await userEvent.selectOptions(screen.getByLabelText('Unit'), '9')
    const quantity = screen.getByLabelText('Expected quantity')
    await userEvent.clear(quantity)
    await userEvent.type(quantity, '10.5')
    await click('Save draft')
    expect(
      await screen.findByText('Pieces must be a whole number, for example 12.'),
    ).toBeInTheDocument()
    expect(saved).toEqual([])
  })

  it('asks to sign in as a farmer', async () => {
    listStatus = 403
    renderPage()
    expect(await screen.findByText('Sign in as a farmer')).toBeInTheDocument()
  })

  it('can try again when the listings did not load', async () => {
    listStatus = 500
    renderPage()
    expect(await screen.findByText('Your listings could not be loaded')).toBeInTheDocument()

    listStatus = 200
    listings = [harvested]
    await click('Try again')
    expect(await screen.findByText('Draft')).toBeInTheDocument()
  })

  it('says that the listings may be old when a reload fails (ATC-103)', async () => {
    listings = [harvested]
    renderPage()
    await screen.findByText('Draft')

    listStatus = 503
    comeBack()

    expect(await screen.findByText('This may be out of date')).toBeInTheDocument()
    expect(screen.getByText('Draft')).toBeInTheDocument()
  })

  it('is shown in Sinhala', async () => {
    usePreferencesStore.getState().setLanguage('si')
    listings = [planned]
    renderPage()

    expect(await screen.findByRole('heading', { name: 'පරීක්ෂණ බෝංචි' })).toBeInTheDocument()
    expect(screen.getByText('අපේක්ෂිතයි, තවම නෙළා නැත')).toBeInTheDocument()
  })
})

describe('Changing a listing (ATC-056)', () => {
  async function openCard(listing: Listing) {
    listings = [listing]
    renderPage()
    await screen.findByRole('heading', { name: 'Test beans' })
  }

  it('publishes a draft, pauses it and publishes it again', async () => {
    await openCard(harvested)
    await click('Publish')
    expect(await screen.findByText('Active')).toBeInTheDocument()
    await click('Pause')
    expect(await screen.findByText('Paused')).toBeInTheDocument()
    await click('Publish again')
    expect(await screen.findByText('Active')).toBeInTheDocument()

    // Each change sends the version of the listing the farmer saw
    expect(changes).toEqual(
      [
        { status: 'ACTIVE', version: 3 },
        { status: 'PAUSED', version: 4 },
        { status: 'ACTIVE', version: 5 },
      ].map((body) => ({ method: 'POST', path: '/api/marketplace/listings/1/status', body })),
    )
  })

  it('warns before closing, and shows no buttons after it', async () => {
    await openCard({ ...harvested, status: 'ACTIVE' })
    await click('Close')
    expect(screen.getByText(/What is not sold goes back to your harvest/)).toBeInTheDocument()
    await click('Keep it')
    expect(changes).toEqual([])

    await click('Close')
    await click('Close this listing')
    expect(await screen.findByText('Closed')).toBeInTheDocument()
    expect(changes).toHaveLength(1)
    expect(changes[0].body).toEqual({ status: 'CLOSED', version: 3 })
    expect(screen.queryByRole('button', { name: 'Edit' })).not.toBeInTheDocument()
  })

  it('does not speak of a harvest when planned produce is closed', async () => {
    await openCard(planned)
    await click('Close')
    expect(screen.getByText(/create a new listing/)).toBeInTheDocument()
  })

  it.each(['SOLD_OUT', 'CLOSED', 'HIDDEN', 'REMOVED'] as const)(
    'has no buttons when %s',
    async (status) => {
      await openCard({ ...harvested, status })
      expect(screen.queryByRole('button', { name: 'Edit' })).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: 'Close' })).not.toBeInTheDocument()
    },
  )

  it('changes the quantity of a harvest listing', async () => {
    await openCard(harvested)
    await click('Edit')
    const quantity = screen.getByLabelText('Quantity to sell (Kilogram)')
    expect(quantity).toHaveValue('1250.5')
    expect(screen.queryByLabelText('Ready to collect from')).not.toBeInTheDocument()
    await userEvent.clear(quantity)
    await click('Save changes')
    expect(await screen.findByText('Enter the quantity.')).toBeInTheDocument()

    await userEvent.type(quantity, '800')
    await click('Save changes')
    expect(await screen.findByText('800 Kilogram')).toBeInTheDocument()
    await waitFor(() =>
      expect(screen.queryByRole('button', { name: 'Save changes' })).not.toBeInTheDocument(),
    )
    expect(changes).toEqual([
      {
        method: 'PUT',
        path: '/api/marketplace/listings/1',
        body: { quantity: 800, readyDate: null, ...noOptions, version: 3, photoIds: [] },
      },
    ])
  })

  it('opens the offers of a published listing, not of a draft or a closed one (ATC-065)', async () => {
    listings = [
      harvested,
      { ...harvested, id: 11, status: 'ACTIVE' },
      { ...harvested, id: 12, status: 'PAUSED' },
      { ...harvested, id: 13, status: 'CLOSED' },
    ]
    renderPage()

    const links = await screen.findAllByRole('link', { name: 'See offers: Test beans' })
    expect(links.map((link) => link.getAttribute('href'))).toEqual([
      '/market/listings/11/offers',
      '/market/listings/12/offers',
    ])
  })

  it('changes planned produce, with a ready date from today', async () => {
    await openCard(planned)
    await click('Edit')
    expect(screen.getByLabelText('Expected quantity (Kilogram)')).toHaveValue('300')
    // Its ready date is in the past
    await click('Save changes')
    expect(
      await screen.findByText('The date cannot be in the past. Choose today or later.'),
    ).toBeInTheDocument()
    const date = screen.getByLabelText('Ready to collect from')
    await userEvent.clear(date)
    await userEvent.type(date, '2099-04-01')
    await click('Save changes')

    await waitFor(() => expect(changes).toHaveLength(1))
    expect(changes[0].body).toEqual({
      quantity: 300,
      readyDate: '2099-04-01',
      ...noOptions,
      photoIds: [],
      version: 0,
    })
  })

  it('takes only whole numbers of pieces', async () => {
    await openCard({ ...harvested, unitId: 9, unit: { nameEn: 'Piece' } })
    await click('Edit')
    await click('Save changes')
    expect(
      await screen.findByText('Pieces must be a whole number, for example 12.'),
    ).toBeInTheDocument()
    expect(changes).toEqual([])
  })

  it.each([
    [400, 'The ready date has passed. Choose Edit, change the date, then publish.'],
    [404, 'This listing was not found. It may have been removed.'],
    [409, 'This listing was changed on another screen. Look at it again, then try again.'],
    [500, 'The listing could not be saved. Check your internet connection and try again.'],
  ])('says why it was not published (%i)', async (status, text) => {
    changeStatus = status
    await openCard(planned)
    await click('Publish')
    expect(await screen.findByText(text)).toBeInTheDocument()
    // The message goes away with the next step
    await click('Edit')
    expect(screen.queryByText(text)).not.toBeInTheDocument()
  })

  it.each([
    [400, /The server did not accept the form/],
    [404, /This listing was not found/],
    [409, /Too little of the harvest is left, or the listing was changed/],
    [500, /The listing could not be saved/],
  ])('keeps the form and says why an edit was not saved (%i)', async (status, text) => {
    changeStatus = status
    await openCard(harvested)
    await click('Edit')
    await click('Save changes')
    expect(await screen.findByText(text)).toBeInTheDocument()
    expect(screen.getByLabelText('Quantity to sell (Kilogram)')).toHaveValue('1250.5')
  })

  it.each([
    ['DRAFT', 'Publish'],
    ['PAUSED', 'Publish again'],
  ] as const)('says when the crop of a %s listing is finished', async (status, button) => {
    changeStatus = 409
    changeCode = 'CROP_FINISHED'
    await openCard({ ...planned, status })
    await click(button)
    expect(await screen.findByText(/This crop is finished/)).toBeInTheDocument()
    expect(screen.queryByText(/changed on another screen/)).not.toBeInTheDocument()
  })

  it('says when the quantity cannot go up because the plot was removed', async () => {
    changeStatus = 409
    changeCode = 'PLOT_REMOVED'
    await openCard(harvested)
    await click('Edit')
    await click('Save changes')
    expect(await screen.findByText(/The plot of this harvest was removed/)).toBeInTheDocument()
  })

  it('sends the version the farmer opened, also when the list has loaded again', async () => {
    changeStatus = 409
    await openCard(planned)
    await click('Edit')
    const date = screen.getByLabelText('Ready to collect from')
    await userEvent.clear(date)
    await userEvent.type(date, '2099-04-01')
    // Changed on another phone: the list loads the newer version after the refusal
    listings = [{ ...planned, quantityTotal: 200, version: 1 }]
    await click('Save changes')
    expect(await screen.findByText(/changed on another screen/)).toBeInTheDocument()
    expect(await screen.findByText('200 Kilogram')).toBeInTheDocument()

    await click('Save changes')
    await waitFor(() => expect(changes).toHaveLength(2))
    expect(changes[1].body).toMatchObject({ version: 0 })
  })
})

describe('What is sold and what is left (ATC-061)', () => {
  const partlySold: Listing = {
    ...harvested,
    status: 'ACTIVE',
    quantityTotal: 60,
    quantityAvailable: 45,
  }

  it.each([
    ['ACTIVE', 45, 'Available', '45 of 60 Kilogram'],
    ['SOLD_OUT', 0, 'Available', '0 of 60 Kilogram'],
    // The unsold part went back to the harvest, so it is not available here any more
    ['CLOSED', 45, 'Sold', '15 of 60 Kilogram'],
  ] as const)('shows it on a listing that is %s', async (status, available, label, amount) => {
    listings = [{ ...partlySold, status, quantityAvailable: available }]
    renderPage()
    expect(await screen.findByText(amount)).toBeInTheDocument()
    expect(screen.getByText(label)).toBeInTheDocument()
  })

  it('does not let the farmer go down to what is already sold', async () => {
    listings = [partlySold]
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Edit' }))
    expect(screen.getByText('15 Kilogram is already sold.')).toBeInTheDocument()
    const quantity = screen.getByLabelText('Quantity to sell (Kilogram)')
    await userEvent.clear(quantity)
    await userEvent.type(quantity, '15')
    await click('Save changes')
    expect(
      await screen.findByText(
        '15 Kilogram is already sold. Enter more than that, or close the listing.',
      ),
    ).toBeInTheDocument()
    expect(changes).toEqual([])

    await userEvent.type(quantity, '.5')
    await click('Save changes')
    await waitFor(() => expect(changes).toHaveLength(1))
  })
})
