import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { FoundListing, Listing } from '../api/queries'
import { marketplaceRoutes, sellerRoutes } from '../routes'

// Made-up crops and links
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
  photoIds: [11, 12],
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
  photoUrls: ['/first-photo', '/second-photo'],
}

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

let sent: unknown[]
let finishUpload: (answer: Response) => void

beforeEach(() => {
  sent = []
  finishUpload = () => {}
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const { pathname } = new URL(String(path), 'http://localhost')
    // A slow connection: the upload waits until the test ends it
    if (init?.method === 'POST' && pathname === '/api/shared/files') {
      return new Promise<Response>((done) => (finishUpload = done))
    }
    if (init?.method === 'POST' || init?.method === 'PUT') {
      sent.push(JSON.parse(String(init.body)))
      return json(200, listing)
    }
    if (pathname === '/api/marketplace/listings/mine') return json(200, [listing])
    if (pathname === '/api/marketplace/listings') {
      return json(200, { items: [forSale], totalItems: 1, totalPages: 1 })
    }
    if (pathname === '/api/marketplace/listings/sources') {
      return json(200, {
        harvests: [
          {
            harvestId: 6,
            crop: beans,
            harvestDate: '2020-12-20',
            available: 60,
            unitId: 5,
            unit: kilogram,
          },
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
    if (pathname === '/api/marketplace/listings/1') return json(200, forSale)
    if (pathname.startsWith('/api/shared/files/')) {
      return json(200, { url: `/own-photo-${pathname.split('/').pop()}` })
    }
    if (pathname === '/api/shared/units') {
      return json(200, [{ id: 5, kind: 'WEIGHT', nameEn: 'Kilogram' }])
    }
    return json(404, { status: 404 })
  })
  // jsdom has no object URLs
  URL.createObjectURL = vi.fn(() => 'blob:preview')
  URL.revokeObjectURL = vi.fn()
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(
    [{ path: 'market', children: [...marketplaceRoutes, ...sellerRoutes] }],
    { initialEntries: [path] },
  )
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

const click = async (name: string) => userEvent.click(await screen.findByRole('button', { name }))

async function openHarvestForm() {
  await click('Create a listing')
  await userEvent.selectOptions(await screen.findByLabelText('Harvest'), '6')
  await userEvent.type(screen.getByLabelText('Quantity to sell (Kilogram)'), '40')
}

async function openPlannedForm() {
  await click('Create a listing')
  await click('Expected, not harvested yet')
  await userEvent.selectOptions(screen.getByLabelText('Crop'), 'Test beans · North Field')
}

const choosePhoto = () =>
  userEvent.upload(
    screen.getByLabelText('Photos of the produce (up to 3, optional)', { selector: 'input' }),
    new File(['x'], 'photo.jpg', { type: 'image/jpeg' }),
  )

const photo = (number: number) => ({ name: `Photo ${String(number)} of Test beans` })

describe('Photos of a listing (ATC-055)', () => {
  it('shows buyers only the first photo in the market', async () => {
    renderAt('/market')

    expect(await screen.findByRole('img', photo(1))).toHaveAttribute('src', '/first-photo')
    expect(screen.queryByRole('img', photo(2))).not.toBeInTheDocument()
  })

  it('shows buyers all photos on the listing page', async () => {
    renderAt('/market/listings/1')

    expect(await screen.findByRole('img', photo(1))).toHaveAttribute('src', '/first-photo')
    expect(screen.getByRole('img', photo(2))).toHaveAttribute('src', '/second-photo')
  })

  it('lets the farmer remove a saved photo and keeps the order of the rest', async () => {
    renderAt('/market/listings')
    expect(await screen.findByRole('img', photo(2))).toHaveAttribute('src', '/own-photo-12')

    await userEvent.click(screen.getByRole('button', { name: 'Edit' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Remove photo 1' }))
    await userEvent.click(screen.getByRole('button', { name: 'Save changes' }))

    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0]).toMatchObject({ photoIds: [12] })
  })

  it.each([
    ['a harvest', openHarvestForm, 'Save draft', [7]],
    ['planned produce', openPlannedForm, 'Save draft', [7]],
    ['a saved listing', () => click('Edit'), 'Save changes', [11, 12, 7]],
  ])('waits for a slow photo before saving %s', async (_case, open, saveLabel, photoIds) => {
    renderAt('/market/listings')
    await open()
    const save = await screen.findByRole('button', { name: saveLabel })
    expect(save).toBeEnabled()

    await choosePhoto()
    await waitFor(() => expect(save).toBeDisabled())
    expect(screen.getByRole('button', { name: 'Cancel' })).toBeEnabled()
    await userEvent.click(save)
    expect(sent).toEqual([])

    finishUpload(json(201, { fileId: 7 }))
    await waitFor(() => expect(save).toBeEnabled())
    await userEvent.click(save)
    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0]).toMatchObject({ photoIds })
  })

  it('lets the farmer save again when the upload fails', async () => {
    renderAt('/market/listings')
    await openHarvestForm()
    const save = screen.getByRole('button', { name: 'Save draft' })
    await choosePhoto()
    await waitFor(() => expect(save).toBeDisabled())

    finishUpload(json(503, { status: 503, code: 'SERVICE_UNAVAILABLE' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('The photo could not be uploaded.')
    await waitFor(() => expect(save).toBeEnabled())
  })
})
