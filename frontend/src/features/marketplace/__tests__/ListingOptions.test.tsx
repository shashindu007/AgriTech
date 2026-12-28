import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { FoundListing, Listing } from '../api/queries'
import { marketplaceRoutes, sellerRoutes } from '../routes'

// Made-up crops and prices
const beans = { nameEn: 'Test beans' }
const kilogram = { nameEn: 'Kilogram' }
const listing: Listing = {
  id: 1,
  listingKind: 'HARVESTED',
  crop: beans,
  quantityTotal: 60,
  quantityAvailable: 60,
  unit: kilogram,
  unitId: 5,
  readyDate: '2020-12-20',
  district: { nameEn: 'Kandy' },
  status: 'ACTIVE',
  version: 3,
}
const forSale: FoundListing = {
  id: 1,
  listingKind: 'HARVESTED',
  crop: beans,
  quantityAvailable: 60,
  unit: kilogram,
  unitKind: 'WEIGHT',
  readyDate: '2020-12-20',
  district: { nameEn: 'Kandy' },
}
const options = {
  askingPricePerUnit: 1380.5,
  minOrderQuantity: 10,
  deliveryOption: 'BOTH' as const,
}

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

let mine: Listing[]
let market: FoundListing[]
let harvestUnit: { unitId: number; unit: { nameEn: string } }
let sent: unknown[]

beforeEach(() => {
  mine = []
  market = []
  harvestUnit = { unitId: 5, unit: kilogram }
  sent = []
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const { pathname } = new URL(String(path), 'http://localhost')
    if (init?.method === 'POST' || init?.method === 'PUT') {
      sent.push(JSON.parse(String(init.body)))
      return json(200, listing)
    }
    if (pathname === '/api/marketplace/listings/mine') return json(200, mine)
    if (pathname === '/api/marketplace/listings') {
      return json(200, { items: market, totalItems: market.length, totalPages: 1 })
    }
    if (pathname === '/api/marketplace/listings/sources') {
      return json(200, {
        harvests: [
          { harvestId: 6, crop: beans, harvestDate: '2020-12-20', available: 60, ...harvestUnit },
        ],
        crops: [
          {
            cropCycleId: 21,
            plotName: 'North Field',
            crop: beans,
            expectedHarvestDate: '2099-03-01',
            plannedQuantity: 500,
            plannedUnitId: 5,
          },
        ],
      })
    }
    if (pathname === '/api/shared/units') {
      return json(200, [
        { id: 5, kind: 'WEIGHT', nameEn: 'Kilogram' },
        { id: 9, kind: 'COUNT', nameEn: 'Piece' },
      ])
    }
    return json(404, { status: 404 })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(
    [{ path: 'market', children: [...marketplaceRoutes, ...sellerRoutes] }],
    {
      initialEntries: [path],
    },
  )
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

const click = (name: string) => userEvent.click(screen.getByRole('button', { name }))
const fill = async (label: string, text: string) => {
  await userEvent.clear(screen.getByLabelText(label))
  await userEvent.type(screen.getByLabelText(label), text)
}
const deliver = (option: string) =>
  userEvent.selectOptions(screen.getByLabelText('Pickup or delivery (optional)'), option)

const PRICE = 'Asking price for 1 Kilogram (Rs, optional)'
const MINIMUM = 'Smallest quantity you sell (Kilogram, optional)'

async function openHarvestForm() {
  renderAt('/market/listings')
  await userEvent.click(await screen.findByRole('button', { name: 'Create a listing' }))
  expect(await screen.findByLabelText('Asking price (Rs, optional)')).toBeInTheDocument()
  expect(screen.getByLabelText('Smallest quantity you sell (optional)')).toBeInTheDocument()
  await userEvent.selectOptions(screen.getByLabelText('Harvest'), '6')
}

describe('What a farmer may add to a listing (ATC-055)', () => {
  it('is sent with a listing from a harvest', async () => {
    await openHarvestForm()
    await fill('Quantity to sell (Kilogram)', '40')
    await fill(PRICE, '380.50')
    await fill(MINIMUM, '10.5')
    await deliver('Farmer delivers')
    await click('Save draft')

    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0]).toMatchObject({
      askingPricePerUnit: 380.5,
      minOrderQuantity: 10.5,
      deliveryOption: 'DELIVERY',
    })
  })

  it('is sent with planned produce, and the labels follow the chosen unit', async () => {
    renderAt('/market/listings')
    await userEvent.click(await screen.findByRole('button', { name: 'Create a listing' }))
    await userEvent.click(
      await screen.findByRole('button', { name: 'Expected, not harvested yet' }),
    )
    await userEvent.selectOptions(screen.getByLabelText('Crop'), 'Test beans · North Field')
    expect(screen.getByLabelText(PRICE)).toBeInTheDocument()
    await userEvent.selectOptions(screen.getByLabelText('Unit'), '9')
    await fill('Asking price for 1 Piece (Rs, optional)', '25')
    const minimum = 'Smallest quantity you sell (Piece, optional)'
    await fill(minimum, '10.5')
    await click('Save draft')
    expect(await screen.findByText(/Pieces must be a whole number/)).toBeInTheDocument()
    expect(sent).toEqual([])

    await fill(minimum, '10')
    await deliver('Buyer collects')
    await click('Save draft')
    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0]).toMatchObject({
      askingPricePerUnit: 25,
      minOrderQuantity: 10,
      deliveryOption: 'PICKUP',
    })
  })

  it.each([
    [PRICE, '0', 'Enter a price above 0, with up to 2 decimals.'],
    [PRICE, '380.505', 'Enter a price above 0, with up to 2 decimals.'],
    [MINIMUM, '0', 'Enter a number above 0, with up to 3 decimals.'],
    [MINIMUM, '40.001', /This is more than the quantity you list/],
  ])('refuses "%s" of %s', async (label, value, message) => {
    await openHarvestForm()
    await fill('Quantity to sell (Kilogram)', '40')
    await fill(label, value)
    await click('Save draft')

    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it('takes only a whole number of pieces from a harvest, and all of it is fine', async () => {
    harvestUnit = { unitId: 9, unit: { nameEn: 'Piece' } }
    await openHarvestForm()
    await fill('Quantity to sell (Piece)', '40')
    const minimum = 'Smallest quantity you sell (Piece, optional)'
    await fill(minimum, '1.5')
    await click('Save draft')
    expect(await screen.findByText(/Pieces must be a whole number/)).toBeInTheDocument()

    await fill(minimum, '40')
    await click('Save draft')
    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0]).toMatchObject({ minOrderQuantity: 40 })
  })

  it('can be changed and removed', async () => {
    mine = [{ ...listing, ...options }]
    renderAt('/market/listings')
    await userEvent.click(await screen.findByRole('button', { name: 'Edit' }))
    expect(screen.getByLabelText(PRICE)).toHaveValue('1380.5')
    expect(screen.getByLabelText(MINIMUM)).toHaveValue('10')
    expect(screen.getByLabelText('Pickup or delivery (optional)')).toHaveValue('BOTH')

    await fill(PRICE, '400')
    await userEvent.clear(screen.getByLabelText(MINIMUM))
    await deliver('Not chosen')
    await click('Save changes')
    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0]).toEqual({
      quantity: 60,
      readyDate: null,
      askingPricePerUnit: 400,
      minOrderQuantity: null,
      deliveryOption: null,
      photoIds: [],
      version: 3,
    })
  })

  it.each([
    ['my listings', '/market/listings'],
    ['the market', '/market'],
  ])('is shown on a card in %s, with the kind of price', async (_page, path) => {
    mine = [{ ...listing, ...options }]
    market = [{ ...forSale, ...options }]
    renderAt(path)
    const heading = await screen.findByRole('heading', { name: 'Test beans' })
    const card = within(heading.closest('section') as HTMLElement)

    expect(card.getByText('Asking price')).toBeInTheDocument()
    expect(card.getByText('Rs 1,380.50')).toBeInTheDocument()
    expect(card.getByText('for 1 Kilogram')).toBeInTheDocument()
    expect(card.getByText('10 Kilogram')).toBeInTheDocument()
    expect(card.getByText('Buyer collects or farmer delivers')).toBeInTheDocument()
  })

  it.each([
    ['my listings', '/market/listings'],
    ['the market', '/market'],
  ])('leaves out what the farmer did not add, in %s', async (_page, path) => {
    mine = [{ ...listing, askingPricePerUnit: null, minOrderQuantity: null, deliveryOption: null }]
    market = [forSale]
    renderAt(path)
    await screen.findByRole('heading', { name: 'Test beans' })

    expect(screen.queryByText('Asking price')).not.toBeInTheDocument()
    expect(screen.queryByText('Smallest quantity')).not.toBeInTheDocument()
    expect(screen.queryByText('Pickup or delivery')).not.toBeInTheDocument()
  })

  it.each([
    ['less than the smallest quantity is left', 8, 'ACTIVE', true],
    ['exactly the smallest quantity is left', 10, 'ACTIVE', false],
    ['the listing is closed', 8, 'CLOSED', false],
  ] as const)('gives the farmer the right note when %s', async (_when, left, status, told) => {
    mine = [{ ...listing, ...options, quantityAvailable: left, status }]
    renderAt('/market/listings')
    await screen.findByRole('heading', { name: 'Test beans' })

    const note = screen.queryByText(
      'Only 8 Kilogram is left. This is less than your smallest quantity, so a buyer can take all of it.',
    )
    expect(note !== null).toBe(told)
    expect(screen.queryAllByText(/a buyer can take all of it/)).toHaveLength(told ? 1 : 0)
  })
})
