import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { ModeratedListing } from '../api/moderationQueries'
import { ModerationListingsPage } from '../pages/ModerationListingsPage'

// Made-up people and produce
const beans: ModeratedListing = {
  listing: {
    id: 30,
    crop: { nameEn: 'Test Beans' },
    district: { nameEn: 'Test District' },
    quantityAvailable: 60,
    unit: { nameEn: 'Kilogram' },
    status: 'ACTIVE',
  },
  user: { id: 2, fullName: 'Test Farmer', roles: ['FARMER'], warnings: 1, openOrders: 0 },
  own: false,
  canHide: true,
  canRemove: true,
  canShowAgain: false,
}

const PATH = '/api/admin/moderation/listings'
let items: ModeratedListing[]
let gets: string[]
let posts: { path: string; body: unknown }[]
let postStatus: number

beforeEach(() => {
  items = [beans]
  gets = []
  posts = []
  postStatus = 204
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    if (init?.method === 'POST') {
      posts.push({ path, body: JSON.parse(String(init.body)) })
      return postStatus === 204
        ? new Response(null, { status: 204 })
        : new Response(JSON.stringify({ status: postStatus }), { status: postStatus })
    }
    if (path.startsWith('/api/shared/files/')) {
      return new Response(JSON.stringify({ url: `/photo-${path.split('/').pop()}` }))
    }
    gets.push(path)
    return new Response(JSON.stringify({ items, totalPages: items.length ? 1 : 0 }))
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function renderPage(address = '/admin/listings') {
  render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <MemoryRouter initialEntries={[address]}>
        <ModerationListingsPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const results = () => screen.findByRole('list', { name: 'Results' })
const click = (name: string) => userEvent.click(screen.getByRole('button', { name }))

describe('ModerationListingsPage', () => {
  it('shows active listings with their seller first', async () => {
    renderPage()

    const list = await results()
    expect(within(list).getByText('Test Beans')).toBeInTheDocument()
    expect(within(list).getByText('Test Farmer')).toBeInTheDocument()
    expect(gets).toEqual([`${PATH}?status=ACTIVE&q=&page=0`])
  })

  it('shows the photos and enlarges one', async () => {
    items = [{ ...beans, listing: { ...beans.listing, photoIds: [11, 12] } }]
    renderPage()

    const photos = within(await screen.findByRole('list', { name: 'Photos of the listing' }))
    expect(await photos.findByRole('img', { name: 'Photo 1 of Test Beans' })).toHaveAttribute(
      'src',
      '/photo-11',
    )
    const second = await photos.findByRole('button', { name: 'Photo 2 of Test Beans' })
    expect(second).toHaveAttribute('aria-pressed', 'false')

    await userEvent.click(second)

    expect(second).toHaveAttribute('aria-pressed', 'true')
  })

  it('searches in the chosen status', async () => {
    renderPage('/admin/listings?page=3')
    await results()

    await click('Hidden by an administrator')
    await userEvent.type(screen.getByLabelText('Search by crop or variety'), ' beans {Enter}')
    await results()

    expect(gets.at(-1)).toBe(`${PATH}?status=HIDDEN&q=beans&page=0`)
  })

  it('removes a listing with a reason, after a warning', async () => {
    renderPage()
    await results()

    await click('Remove the listing')
    expect(screen.getByText(/cannot be undone/)).toBeInTheDocument()
    await click('Yes, remove it')
    expect(await screen.findByText('Write the reason.')).toBeInTheDocument()
    expect(posts).toHaveLength(0)
    await userEvent.type(screen.getByLabelText('Reason'), 'Not real')
    await click('Yes, remove it')

    expect(await screen.findByText('The listing is removed.')).toBeInTheDocument()
    expect(posts).toEqual([{ path: `${PATH}/30/remove`, body: { reason: 'Not real' } }])
  })

  it('hides a listing', async () => {
    renderPage()
    await results()

    await click('Hide the listing')
    expect(screen.queryByText(/cannot be undone/)).not.toBeInTheDocument()
    expect(screen.getByText(/The farmer reads this. If there is a report/)).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Reason'), 'Wrong crop')
    await click('Yes, hide it')

    expect(await screen.findByText('The listing is hidden.')).toBeInTheDocument()
    expect(posts).toEqual([{ path: `${PATH}/30/hide`, body: { reason: 'Wrong crop' } }])
  })

  it('shows a hidden listing again', async () => {
    items = [{ ...beans, canHide: false, canShowAgain: true }]
    renderPage('/admin/listings?status=HIDDEN')
    await results()

    await click('Show again')
    await userEvent.type(screen.getByLabelText('Reason'), 'Fixed')
    await click('Yes, show again')

    expect(await screen.findByText('The listing is not hidden any more.')).toBeInTheDocument()
    expect(posts).toEqual([{ path: `${PATH}/30/show-again`, body: { reason: 'Fixed' } }])
  })

  it('has no buttons on my own listing', async () => {
    items = [{ ...beans, own: true, canHide: false, canRemove: false }]
    renderPage()

    expect(await results()).toHaveTextContent('This is your own listing')
    expect(screen.queryByRole('button', { name: 'Remove the listing' })).not.toBeInTheDocument()
  })

  it('says when the listing changed in the meantime', async () => {
    postStatus = 409
    renderPage()
    await results()

    await click('Remove the listing')
    await userEvent.type(screen.getByLabelText('Reason'), 'Not real')
    await click('Yes, remove it')

    expect(await screen.findByText(/handled already or changed/)).toBeInTheDocument()
  })

  it('says when nothing is found', async () => {
    items = []
    renderPage('/admin/listings?q=nothing')

    expect(await screen.findByText('No listings found')).toBeInTheDocument()
  })
})
