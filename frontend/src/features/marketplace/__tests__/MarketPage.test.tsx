import { onlineManager, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import i18n from '../../../i18n'
import { useSessionStore } from '../../../stores/session'
import type { FoundListing } from '../api/queries'
import { marketplaceRoutes } from '../routes'
import { accessibilityProblems } from '../../../test/axe'

// Made-up listings
const beans: FoundListing = {
  id: 1,
  listingKind: 'HARVESTED',
  crop: { nameEn: 'Test beans', nameSi: 'බෝංචි' },
  variety: { nameEn: 'Test green' },
  gradeCode: 'A',
  quantityAvailable: 1250.5,
  unit: { nameEn: 'Kilogram', nameSi: 'කිලෝග්‍රෑම්' },
  readyDate: '2020-12-20',
  district: { nameEn: 'Kandy', nameSi: 'මහනුවර' },
}
const tomatoes: FoundListing = {
  id: 2,
  listingKind: 'PLANNED',
  crop: { nameEn: 'Test tomato' },
  variety: undefined,
  gradeCode: undefined,
  quantityAvailable: 300,
  unit: { nameEn: 'Kilogram' },
  readyDate: '2021-03-01',
  district: { nameEn: 'Matale' },
}

type Answer = { items: FoundListing[]; totalItems: number; totalPages: number }
const found = (...items: FoundListing[]): Answer => ({
  items,
  totalItems: items.length,
  totalPages: items.length ? 1 : 0,
})
const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

/** What was asked: [text, page] */
let asked: [string | null, string | null][]
let answer: (text: string, page: number) => Response | Promise<Response>

beforeEach(() => {
  asked = []
  answer = () => json(200, found(beans, tomatoes))
  vi.stubGlobal('scrollTo', vi.fn())
  vi.stubGlobal('fetch', async (path: string) => {
    const address = new URL(String(path), 'http://localhost')
    if (address.pathname !== '/api/marketplace/listings') return json(404, { status: 404 })
    const [text, page] = [address.searchParams.get('q'), address.searchParams.get('page')]
    asked.push([text, page])
    return answer(text ?? '', Number(page))
  })
})

afterEach(async () => {
  vi.unstubAllGlobals()
  useSessionStore.getState().clear()
  onlineManager.setOnline(true)
  await act(() => i18n.changeLanguage('en'))
})

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: 'market', children: marketplaceRoutes }], {
    initialEntries: [path],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

const box = () => screen.getByRole('searchbox', { name: 'Search by crop or variety' })
const click = (name: string) => userEvent.click(screen.getByRole('button', { name }))

describe('Market page (ATC-057)', () => {
  it('shows the produce for sale, and marks what is not harvested yet', async () => {
    renderAt('/market')

    expect(await screen.findByText('2 listings found')).toBeInTheDocument()
    const cards = within(screen.getByRole('list', { name: 'Produce for sale' }))
      .getAllByRole('listitem')
      .map((card) => within(card))
    expect(cards[0].getByRole('heading', { name: 'Test beans' })).toBeInTheDocument()
    expect(cards[0].getByText('Harvested')).toBeInTheDocument()
    expect(cards[0].getByText('Test green · Grade A')).toBeInTheDocument()
    expect(cards[0].getByText('Available')).toBeInTheDocument()
    expect(cards[0].getByText('1,250.5 Kilogram')).toBeInTheDocument()
    expect(cards[0].getByText('Kandy')).toBeInTheDocument()
    expect(cards[1].getByText('Expected, not harvested yet')).toBeInTheDocument()
    expect(cards[1].getByText('Expected quantity')).toBeInTheDocument()
    expect(cards[1].getByText('Ready to collect from')).toBeInTheDocument()
    expect(asked).toEqual([['', '0']])
    expect(await accessibilityProblems()).toEqual([])
  })

  it('shows the way to their own listings only to farmers, who sell', async () => {
    useSessionStore.getState().signIn('token-1', { id: 1, roles: ['BUYER'] })
    renderAt('/market')
    expect(await screen.findByText('2 listings found')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'See my listings' })).not.toBeInTheDocument()

    act(() => useSessionStore.getState().signIn('token-1', { id: 1, roles: ['FARMER'] }))

    expect(screen.getByRole('link', { name: 'See my listings' })).toHaveAttribute(
      'href',
      '/market/listings',
    )
  })

  it('searches on Enter and keeps the text in the address', async () => {
    const router = renderAt('/market')
    await screen.findByText('2 listings found')
    answer = () => json(200, found(beans))
    await userEvent.type(box(), '  red beans & 5% {Enter}')

    expect(await screen.findByText('1 listing found')).toBeInTheDocument()
    expect(asked.at(-1)).toEqual(['red beans & 5%', '0'])
    expect(new URLSearchParams(router.state.location.search).get('q')).toBe('red beans & 5%')
  })

  it('keeps the focus after a search, so a keyboard user can go on', async () => {
    renderAt('/market')
    await screen.findByText('2 listings found')
    await userEvent.type(box(), 'beans{Enter}')
    await waitFor(() => expect(asked.at(-1)).toEqual(['beans', '0']))
    expect(box()).toHaveFocus()

    await userEvent.type(box(), ' green')
    await click('Search')
    await waitFor(() => expect(asked.at(-1)).toEqual(['beans green', '0']))
    expect(screen.getByRole('button', { name: 'Search' })).toHaveFocus()
  })

  it('opens a shared link, and the back button brings back the text and its results', async () => {
    answer = (text) => json(200, found(text === 'tomato' ? tomatoes : beans))
    const router = renderAt('/market?q=beans')
    expect(await screen.findByRole('searchbox')).toHaveValue('beans')
    await screen.findByRole('heading', { name: 'Test beans' })

    await userEvent.clear(box())
    await userEvent.type(box(), 'tomato')
    await click('Search')
    expect(await screen.findByRole('heading', { name: 'Test tomato' })).toBeInTheDocument()

    await act(() => router.navigate(-1))
    expect(await screen.findByRole('heading', { name: 'Test beans' })).toBeInTheDocument()
    expect(box()).toHaveValue('beans')
  })

  it('helps when nothing is found, and can show all produce again', async () => {
    answer = (text) => json(200, text ? found() : found(beans))
    renderAt('/market?q=xyz')

    expect(await screen.findByText('No produce found for “xyz”')).toBeInTheDocument()
    expect(screen.getByText(/Check the spelling/)).toBeInTheDocument()
    await click('Show all produce')
    expect(await screen.findByRole('heading', { name: 'Test beans' })).toBeInTheDocument()
    expect(box()).toHaveValue('')
  })

  it('says when no produce is for sale at all', async () => {
    answer = () => json(200, found())
    renderAt('/market')

    expect(await screen.findByText('No produce for sale now')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Show all produce' })).not.toBeInTheDocument()
  })

  it('never shows old results as the answer to a new text', async () => {
    renderAt('/market')
    await screen.findByRole('heading', { name: 'Test beans' })
    let send = (_: Response) => {}
    answer = () => new Promise<Response>((resolve) => (send = resolve))
    await userEvent.type(box(), 'tomato{Enter}')

    expect(await screen.findByText('Loading…')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Test beans' })).not.toBeInTheDocument()
    send(json(200, found(tomatoes)))
    expect(await screen.findByRole('heading', { name: 'Test tomato' })).toBeInTheDocument()
  })

  it('has pages, and a new text starts again at the first one', async () => {
    answer = (_, page) =>
      json(200, { items: [page === 0 ? beans : tomatoes], totalItems: 21, totalPages: 2 })
    const router = renderAt('/market?q=test')
    expect(await screen.findByText('Page 1 of 2')).toBeInTheDocument()
    await click('Next')

    expect(await screen.findByRole('heading', { name: 'Test tomato' })).toBeInTheDocument()
    expect(screen.getByText('Page 2 of 2')).toBeInTheDocument()
    expect(router.state.location.search).toBe('?q=test&page=2')

    await userEvent.type(box(), 's{Enter}')
    await waitFor(() => expect(asked.at(-1)).toEqual(['tests', '0']))
  })

  it.each(['0', '-1', 'abc', '99999999999'])('reads a wrong page %s as the first', async (page) => {
    renderAt(`/market?page=${page}`)
    await screen.findByText('2 listings found')
    expect(asked).toEqual([['', '0']])
  })

  it('leads back from a page that is not there any more', async () => {
    answer = (_, page) =>
      json(200, { items: page === 0 ? [beans] : [], totalItems: 1, totalPages: 1 })
    renderAt('/market?q=beans&page=5')
    expect(await screen.findByText('There is nothing on this page')).toBeInTheDocument()
    await click('Go to the first page')
    expect(await screen.findByRole('heading', { name: 'Test beans' })).toBeInTheDocument()
    expect(asked.at(-1)).toEqual(['beans', '0'])
  })

  it('says when the search failed, and can try again', async () => {
    answer = () => json(500, { status: 500 })
    renderAt('/market')
    expect(await screen.findByText('The produce could not be loaded')).toBeInTheDocument()

    answer = () => json(200, found(beans))
    await click('Try again')
    expect(await screen.findByRole('heading', { name: 'Test beans' })).toBeInTheDocument()
  })

  it('says so when the page is opened without internet, and loads when it is back', async () => {
    act(() => onlineManager.setOnline(false))
    answer = () => Promise.reject(new TypeError('Failed to fetch'))
    renderAt('/market')
    expect(await screen.findByText('The produce could not be loaded')).toBeInTheDocument()
    expect(screen.queryByText('Loading…')).not.toBeInTheDocument()

    answer = () => json(200, found(beans))
    act(() => onlineManager.setOnline(true))
    expect(await screen.findByRole('heading', { name: 'Test beans' })).toBeInTheDocument()
  })

  /** Loads the page again in the background, as after a lost connection */
  const reload = () => {
    act(() => onlineManager.setOnline(false))
    act(() => onlineManager.setOnline(true))
  }

  it('keeps the list and says that it may be old when a reload fails', async () => {
    renderAt('/market')
    await screen.findByRole('heading', { name: 'Test beans' })
    answer = () => json(500, { status: 500 })
    reload()

    expect(await screen.findByRole('alert')).toHaveTextContent('This list may be old')
    expect(screen.getByRole('heading', { name: 'Test beans' })).toBeInTheDocument()

    answer = () => json(200, found(tomatoes))
    await click('Try again')
    expect(await screen.findByText('1 listing found')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('takes the list away when a reload says that the user is signed out', async () => {
    renderAt('/market')
    await screen.findByRole('heading', { name: 'Test beans' })
    answer = () => json(401, { status: 401 })
    reload()

    expect(await screen.findByText('Sign in to see the market')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Test beans' })).not.toBeInTheDocument()
  })

  it.each([401, 403])('asks to sign in when the server refuses (%i)', async (status) => {
    answer = () => json(status, { status })
    renderAt('/market')
    expect(await screen.findByText('Sign in to see the market')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
  })

  it('shows Sinhala names', async () => {
    await act(() => i18n.changeLanguage('si'))
    renderAt('/market')
    expect(await screen.findByRole('heading', { name: 'බෝංචි' })).toBeInTheDocument()
    expect(screen.getByText('1,250.5 කිලෝග්‍රෑම්')).toBeInTheDocument()
    // No Sinhala name yet: the English one is shown
    expect(screen.getByRole('heading', { name: 'Test tomato' })).toBeInTheDocument()
  })
})
