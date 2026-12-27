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

beforeEach(() => {
  sent = []
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const { pathname } = new URL(String(path), 'http://localhost')
    if (init?.method === 'PUT') {
      sent.push(JSON.parse(String(init.body)))
      return json(200, listing)
    }
    if (pathname === '/api/marketplace/listings/mine') return json(200, [listing])
    if (pathname === '/api/marketplace/listings') {
      return json(200, { items: [forSale], totalItems: 1, totalPages: 1 })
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
})
