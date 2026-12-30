import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import i18n from '../../../i18n'
import type { Supply, SupplyFilterOptions } from '../api/supplies'
import { readSupplyFilters } from '../hooks/useSupplyAddress'
import { supplyRoutes } from '../routes'

// Made-up products and dealers
const seeds: Supply = {
  id: 1,
  category: { nameEn: 'Seeds', nameSi: 'බීජ' },
  name: 'Test Seeds',
  brand: 'Test Brand',
  description: 'Made-up seeds.',
  packageSize: 0.5,
  packageUnit: { nameEn: 'Kilogram' },
  priceLkr: 1250.5,
  stockStatus: 'LOW',
  suitableCrops: [{ nameEn: 'Test beans' }, { nameEn: 'Test tomato' }],
  dealer: { id: 5, businessName: 'Test Agro', district: { nameEn: 'Kandy' }, hasShop: true },
}
const spade: Supply = {
  ...seeds,
  id: 2,
  name: 'Test Spade',
  stockStatus: 'OUT',
  suitableCrops: [],
  dealer: { ...seeds.dealer, businessName: 'Test Tools', hasShop: false },
}
const options: SupplyFilterOptions = {
  categories: [
    { id: 1, nameEn: 'Seeds', nameSi: 'බීජ' },
    { id: 4, nameEn: 'Tools' },
  ],
  crops: [{ id: 3, nameEn: 'Test beans' }],
  districts: [{ id: 4, nameEn: 'Kandy' }],
}
const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })
const found = (items: Supply[], totalItems = items.length) =>
  json(200, { items, totalItems, totalPages: Math.ceil(totalItems / 20) })

let asked: Record<string, string>[]
let answer: () => Response
let optionsAnswer: () => Response

beforeEach(() => {
  asked = []
  answer = () => found([seeds, spade], 45)
  optionsAnswer = () => json(200, options)
  vi.stubGlobal('scrollTo', vi.fn())
  vi.stubGlobal('fetch', async (path: string) => {
    const address = new URL(String(path), 'http://localhost')
    if (address.pathname === '/api/inputshop/products/filter-options') return optionsAnswer()
    asked.push(Object.fromEntries(address.searchParams))
    return answer()
  })
})

afterEach(async () => {
  vi.unstubAllGlobals()
  await act(() => i18n.changeLanguage('en'))
})

async function openAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(supplyRoutes, { initialEntries: [path] })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  await screen.findByRole('heading', { level: 1 })
  // On a phone the filters are closed at first
  await userEvent.click(screen.getByRole('button', { name: /^Filters|^පෙරහන්/ }))
  return router
}

const card = async (name: string) =>
  within((await screen.findByRole('heading', { name })).closest('li') as HTMLElement)
const choose = async (list: string, choice: string) => {
  await waitFor(() => expect(screen.getByLabelText(list)).toBeEnabled())
  await userEvent.selectOptions(screen.getByLabelText(list), choice)
}
const lowest = () => screen.getByLabelText('Lowest price for one package (Rs)')
const highest = () => screen.getByLabelText('Highest price for one package (Rs)')

describe('SuppliesPage (ATC-080)', () => {
  it('shows a product with its price, stock, dealer and checked crops', async () => {
    await openAt('/supplies')

    const product = await card('Test Seeds')
    for (const text of ['Low stock', 'Seeds · Test Brand', '0.5 Kilogram', 'Kandy']) {
      expect(product.getByText(text)).toBeInTheDocument()
    }
    expect(product.getByText(/1,250\.50/)).toBeInTheDocument()
    expect(
      product.getByText('Suitable for (checked by an administrator): Test beans, Test tomato'),
    ).toBeInTheDocument()
    expect(product.getByRole('link', { name: 'Test Agro' })).toHaveAttribute('href', '/shops/5')
    expect(screen.getByText('45 products found')).toBeInTheDocument()
  })

  it('says nothing about crops that nobody checked, and links only to a shop that is there', async () => {
    await openAt('/supplies')

    const product = await card('Test Spade')
    expect(product.queryByText(/Suitable for/)).not.toBeInTheDocument()
    expect(product.getByText(/Test Tools/)).toBeInTheDocument()
    expect(product.queryByRole('link', { name: 'Test Tools' })).not.toBeInTheDocument()
  })

  it('opens a product, and the way back keeps the filters (ATC-081)', async () => {
    const router = await openAt('/supplies?districtId=4')
    await userEvent.click(
      await screen.findByRole('link', { name: 'See the details of Test Seeds' }),
    )

    await waitFor(() => expect(router.state.location.pathname).toBe('/supplies/1'))
    expect(await screen.findByRole('link', { name: 'Back to farm supplies' })).toHaveAttribute(
      'href',
      '/supplies?districtId=4',
    )
  })

  it('combines all filters, from the first page, and keeps them in the address', async () => {
    const router = await openAt('/supplies?page=3')
    expect(asked.at(-1)).toEqual({ page: '2' })

    await choose('Category', 'Seeds')
    await choose('Suitable for crop', 'Test beans')
    await choose('District of the dealer', 'Kandy')
    await choose('Availability', 'Only what is in stock')
    await userEvent.type(lowest(), '100{Enter}')
    await userEvent.type(highest(), '1500.50{Enter}')

    await waitFor(() =>
      expect(asked.at(-1)).toEqual({
        page: '0',
        categoryId: '1',
        cropId: '3',
        districtId: '4',
        inStock: 'true',
        minPrice: '100',
        maxPrice: '1500.50',
      }),
    )
    expect(screen.getByRole('button', { name: 'Filters (6)' })).toBeInTheDocument()
    expect(router.state.location.search).toBe(
      '?categoryId=1&cropId=3&districtId=4&inStock=true&minPrice=100&maxPrice=1500.50',
    )
  })

  it('keeps the filters on the next page', async () => {
    await openAt('/supplies?districtId=4')
    await userEvent.click(await screen.findByRole('button', { name: 'Next' }))
    await waitFor(() => expect(asked.at(-1)).toEqual({ districtId: '4', page: '1' }))
  })

  it('says clearly when nothing matches, and can clear the filters', async () => {
    answer = () => found([])
    const router = await openAt('/supplies?categoryId=4&maxPrice=10')
    const message = await screen.findByText('No products match these filters')

    answer = () => found([seeds])
    const empty = within(message.parentElement as HTMLElement)
    await userEvent.click(empty.getByRole('button', { name: 'Clear filters' }))

    await card('Test Seeds')
    expect(router.state.location.search).toBe('')
    expect(highest()).toHaveValue('')
  })

  it('says when there are no supplies at all', async () => {
    answer = () => found([])
    await openAt('/supplies')
    expect(await screen.findByText('There are no farm supplies yet')).toBeInTheDocument()
  })

  it('does not send a wrong price, and says when the prices are the wrong way round', async () => {
    await openAt('/supplies?minPrice=500')
    const before = asked.length

    await userEvent.type(highest(), '1.234')
    await userEvent.tab()
    expect(highest()).toHaveAccessibleDescription(/Enter an amount above 0/)
    expect(asked).toHaveLength(before)

    await userEvent.clear(highest())
    await userEvent.type(highest(), '100{Enter}')
    expect(highest()).toHaveAccessibleDescription('The highest price is below the lowest price.')
  })

  it('can load again after an error, also when the filter lists fail', async () => {
    answer = () => json(500, { status: 500 })
    optionsAnswer = () => json(500, { status: 500 })
    await openAt('/supplies')
    expect(await screen.findByText('The supplies could not be loaded')).toBeInTheDocument()
    expect(await screen.findAllByText(/This list could not be loaded/)).toHaveLength(3)

    answer = () => found([seeds])
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
    await card('Test Seeds')
  })

  it('offers a way back from a page that is gone', async () => {
    answer = () => json(200, { items: [], totalItems: 3, totalPages: 1 })
    await openAt('/supplies?page=9')
    await userEvent.click(await screen.findByRole('button', { name: 'Go to the first page' }))
    await waitFor(() => expect(asked.at(-1)).toEqual({ page: '0' }))
  })

  it('is in Sinhala too', async () => {
    await act(() => i18n.changeLanguage('si'))
    await openAt('/supplies')
    expect(screen.getByRole('heading', { level: 1, name: 'ගොවි සැපයුම්' })).toBeInTheDocument()
    expect((await card('Test Seeds')).getByText('බීජ · Test Brand')).toBeInTheDocument()
  })
})

describe('readSupplyFilters', () => {
  it('leaves out every value that is not valid', () => {
    const wrong = 'categoryId=x&cropId=0&districtId=-1&minPrice=-5&maxPrice=1.234&inStock=yes'
    expect(readSupplyFilters(new URLSearchParams(wrong))).toEqual({})
  })
})
