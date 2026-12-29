import { onlineManager, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import i18n from '../../../i18n'
import type { FoundListing, ListingFilterOptions } from '../api/queries'
import { readListingFilters } from '../hooks/useMarketAddress'
import { marketplaceRoutes } from '../routes'

// Made-up listings
const beans: FoundListing = {
  id: 1,
  listingKind: 'HARVESTED',
  crop: { nameEn: 'Test beans' },
  quantityAvailable: 60,
  unit: { nameEn: 'Kilogram' },
  readyDate: '2020-12-20',
  district: { nameEn: 'Kandy' },
}
const options: ListingFilterOptions = {
  crops: [
    { id: 3, nameEn: 'Test beans', nameSi: 'බෝංචි' },
    { id: 8, nameEn: 'Test tomato' },
  ],
  districts: [{ id: 4, nameEn: 'Kandy', nameSi: 'මහනුවර' }],
  grades: ['A', 'B'],
}
const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

let asked: Record<string, string>[]
let answer: () => Response | Promise<Response>
let optionsAnswer: () => Response | Promise<Response>

beforeEach(() => {
  asked = []
  answer = () => json(200, { items: [beans], totalItems: 45, totalPages: 3 })
  optionsAnswer = () => json(200, options)
  vi.stubGlobal('scrollTo', vi.fn())
  vi.stubGlobal('fetch', async (path: string) => {
    const address = new URL(String(path), 'http://localhost')
    if (address.pathname === '/api/marketplace/listings/filter-options') return optionsAnswer()
    asked.push(Object.fromEntries(address.searchParams))
    return answer()
  })
})

afterEach(async () => {
  vi.unstubAllGlobals()
  onlineManager.setOnline(true)
  await act(() => i18n.changeLanguage('en'))
})

/** Opens the page as on a phone, where the filters are closed at first. */
async function openAt(path: string, openFilters = true) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: 'market', children: marketplaceRoutes }], {
    initialEntries: ['/market/terms', path],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  await waitFor(() => expect(screen.getByLabelText('Crop')).toBeEnabled())
  if (openFilters) await userEvent.click(screen.getByRole('button', { name: /^Filters/ }))
  return router
}

const lastAsked = () => asked.at(-1)
const choose = (list: string, choice: string) =>
  userEvent.selectOptions(screen.getByLabelText(list), choice)

describe('Filters and sorting of the Market page (ATC-058)', () => {
  it('asks the server again for each filter, from the first page, and keeps the text', async () => {
    const router = await openAt('/market?q=beans&page=3')
    expect(lastAsked()).toEqual({ q: 'beans', sort: 'NEWEST', page: '2' })

    await choose('Crop', 'Test beans')
    await choose('District', 'Kandy')
    await choose('Quality grade', 'Grade A')
    await choose('Harvested or expected', 'Harvested')
    await userEvent.type(screen.getByLabelText('Minimum quantity (kg)'), '50.5{Enter}')
    fireEvent.change(screen.getByLabelText('Ready by'), { target: { value: '2027-01-15' } })

    await waitFor(() =>
      expect(lastAsked()).toEqual({
        q: 'beans',
        sort: 'NEWEST',
        page: '0',
        cropId: '3',
        districtId: '4',
        grade: 'A',
        kind: 'HARVESTED',
        minKg: '50.5',
        readyBy: '2027-01-15',
      }),
    )
    expect(screen.getByRole('button', { name: 'Filters (6)' })).toBeInTheDocument()
    expect(router.state.location.search).toBe(
      '?q=beans&cropId=3&districtId=4&grade=A&kind=HARVESTED&minKg=50.5&readyBy=2027-01-15',
    )
  })

  it('sorts, and leaves the normal order out of the address', async () => {
    const router = await openAt('/market?districtId=4')
    await choose('Sort by', 'Available soonest')
    await waitFor(() => expect(lastAsked()).toMatchObject({ sort: 'SOONEST', districtId: '4' }))
    expect(router.state.location.search).toBe('?districtId=4&sort=SOONEST')

    await choose('Sort by', 'Newest listings')
    expect(router.state.location.search).toBe('?districtId=4')
  })

  it('opens a shared link, keeps the filters on the next page and with a new text', async () => {
    await openAt('/market?cropId=3&minKg=50&sort=SOONEST')
    expect(screen.getByLabelText('Crop')).toHaveDisplayValue('Test beans')
    expect(screen.getByLabelText('Minimum quantity (kg)')).toHaveValue('50')
    expect(screen.getByLabelText('Sort by')).toHaveDisplayValue('Available soonest')

    const kept = { cropId: '3', minKg: '50', sort: 'SOONEST' }
    await userEvent.click(await screen.findByRole('button', { name: 'Next' }))
    await waitFor(() => expect(lastAsked()).toEqual({ ...kept, q: '', page: '1' }))
    await userEvent.type(screen.getByRole('searchbox'), 'green{Enter}')
    await waitFor(() => expect(lastAsked()).toEqual({ ...kept, q: 'green', page: '0' }))
  })

  it('helps when the filters leave nothing, and can clear them', async () => {
    answer = () => json(200, { items: [], totalItems: 0, totalPages: 0 })
    const router = await openAt('/market?q=beans&districtId=4&sort=SOONEST', false)
    const title = 'No produce for “beans” matches these filters'
    const empty = within((await screen.findByText(title)).parentElement as HTMLElement)

    answer = () => json(200, { items: [beans], totalItems: 1, totalPages: 1 })
    await userEvent.click(empty.getByRole('button', { name: 'Clear filters' }))
    expect(await screen.findByRole('heading', { name: 'Test beans' })).toBeInTheDocument()
    expect(router.state.location.search).toBe('?q=beans&sort=SOONEST')
    expect(screen.queryByRole('button', { name: 'Clear filters' })).not.toBeInTheDocument()
  })

  it('says how to fix a wrong quantity and does not send it', async () => {
    await openAt('/market?districtId=4')
    const before = asked.length
    const quantity = screen.getByLabelText('Minimum quantity (kg)')
    await userEvent.type(quantity, '-5')
    expect(quantity).not.toHaveAttribute('aria-invalid')
    await userEvent.tab()

    expect(quantity).toHaveAccessibleDescription(/Enter a number above 0/)
    expect(asked).toHaveLength(before)

    await userEvent.click(screen.getByRole('button', { name: 'Clear filters' }))
    expect(screen.getByLabelText('Minimum quantity (kg)')).toHaveValue('')
  })

  it('uses a quantity when the field is left, and an empty one removes the filter', async () => {
    const router = await openAt('/market')
    const quantity = screen.getByLabelText('Minimum quantity (kg)')
    await userEvent.type(quantity, '200')
    expect(router.state.location.search).toBe('')
    await userEvent.tab()
    expect(router.state.location.search).toBe('?minKg=200')

    await userEvent.clear(quantity)
    await userEvent.tab()
    expect(router.state.location.search).toBe('')
  })

  it('waits for the full year of a typed date', async () => {
    const router = await openAt('/market')
    const date = screen.getByLabelText('Ready by')
    fireEvent.change(date, { target: { value: '0002-01-15' } })
    expect(router.state.location.search).toBe('')
    expect(date).toHaveValue('0002-01-15')
    fireEvent.change(date, { target: { value: '2027-01-15' } })
    expect(router.state.location.search).toBe('?readyBy=2027-01-15')
    fireEvent.change(date, { target: { value: '' } })
    expect(router.state.location.search).toBe('')
  })

  it('shows a filter of an old link that is not for sale any more', async () => {
    await openAt('/market?cropId=999')
    expect(screen.getByLabelText('Crop')).toHaveDisplayValue('Not for sale now')
    await choose('Crop', 'All crops')
    await waitFor(() => expect(lastAsked()).not.toHaveProperty('cropId'))
    expect(screen.queryByText('Not for sale now')).not.toBeInTheDocument()
  })

  it('opens and closes the filters with the button', async () => {
    await openAt('/market', false)
    const button = screen.getByRole('button', { name: 'Filters' })
    expect(button).toHaveAttribute('aria-expanded', 'false')
    expect(screen.getByLabelText('Crop')).not.toBeVisible()
    await userEvent.click(button)
    expect(button).toHaveAttribute('aria-expanded', 'true')
    expect(screen.getByLabelText('Crop')).toBeVisible()
  })

  it('says when the lists did not load without internet, and loads them when it is back', async () => {
    act(() => onlineManager.setOnline(false))
    optionsAnswer = () => Promise.reject(new TypeError('Failed to fetch'))
    const opened = openAt('/market')
    expect(
      await screen.findAllByText('This list could not be loaded. Reload the page to try again.'),
    ).toHaveLength(3)
    expect(screen.getByLabelText('Crop')).toBeDisabled()

    optionsAnswer = () => json(200, options)
    act(() => onlineManager.setOnline(true))
    await opened
    expect(
      screen.queryByText('This list could not be loaded. Reload the page to try again.'),
    ).not.toBeInTheDocument()
  })

  it('shows Sinhala names in the lists', async () => {
    await openAt('/market')
    await act(() => i18n.changeLanguage('si'))
    expect(screen.getByRole('option', { name: 'බෝංචි' })).toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'මහනුවර' })).toBeInTheDocument()
  })
})

describe('readListingFilters', () => {
  it.each([
    'cropId=0',
    'districtId=abc',
    'grade=ABCDEFGHIJK',
    'grade=%00',
    'kind=other',
    'minKg=0',
    'minKg=1.2345',
    'readyBy=2027-02-30',
    '',
  ])('ignores %s', (query) => {
    expect(readListingFilters(new URLSearchParams(query))).toEqual({})
  })
})
