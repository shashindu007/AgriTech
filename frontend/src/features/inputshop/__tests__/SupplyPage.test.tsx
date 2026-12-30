import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import i18n from '../../../i18n'
import { accessibilityProblems } from '../../../test/axe'
import type { SupplyDetails } from '../api/supplies'
import { supplyRoutes } from '../routes'

// A made-up product and dealer
const details: SupplyDetails = {
  product: {
    id: 1,
    category: { nameEn: 'Fertilizer' },
    name: 'Test Fertilizer',
    brand: 'Test Brand',
    description: 'Made-up words from a label.',
    packageSize: 50,
    packageUnit: { nameEn: 'Kilogram' },
    priceLkr: 8250,
    stockStatus: 'LOW',
    suitableCrops: [{ nameEn: 'Test beans' }],
    dealer: { id: 5, businessName: 'Test Agro', district: { nameEn: 'Kandy' }, hasShop: true },
  },
  photoUrls: ['/test-1.jpg', '/test-2.jpg'],
  shop: { address: '12 Test Street', phone: '+94110000000', openingHours: 'Every day' },
}

let asked: string[]
let answer: () => Response

beforeEach(() => {
  asked = []
  answer = () => Response.json(details)
  vi.stubGlobal('scrollTo', vi.fn())
  vi.stubGlobal('fetch', async (path: string) => {
    asked.push(new URL(String(path), 'http://localhost').pathname)
    return answer()
  })
})

afterEach(async () => {
  vi.unstubAllGlobals()
  await act(() => i18n.changeLanguage('en'))
})

function openAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(supplyRoutes, { initialEntries: [path] })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

describe('SupplyPage (ATC-081)', () => {
  it('shows the product, its photos and who sells it', async () => {
    openAt('/supplies/1')

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Test Fertilizer' }),
    ).toBeInTheDocument()
    for (const text of [
      'Fertilizer · Test Brand',
      'Made-up words from a label.',
      '50 Kilogram',
      'Rs 8,250',
      'Low stock',
      'Suitable for (checked by an administrator): Test beans',
      'Verified dealer',
      '12 Test Street',
      'Every day',
    ]) {
      expect(screen.getByText(text)).toBeInTheDocument()
    }
    expect(screen.getAllByRole('img', { name: /^Photo \d of Test Fertilizer$/ })).toHaveLength(2)
    expect(screen.getByRole('heading', { name: 'Test Agro' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /11/ })).toHaveAttribute('href', 'tel:+94110000000')
    expect(asked).toEqual(['/api/inputshop/products/1'])
    expect(await accessibilityProblems()).toEqual([])
  })

  it('warns to follow official recommendations and the label', async () => {
    openAt('/supplies/1')

    expect(await screen.findByText('Before you buy or use it')).toBeVisible()
    expect(
      screen.getByText(/must follow official recommendations and the product label/),
    ).toBeVisible()
  })

  it('shows the warning also for a product without photos, crops and a shop', async () => {
    answer = () =>
      Response.json({
        product: { ...details.product, suitableCrops: [], stockStatus: 'OUT' },
        photoUrls: [],
        shop: null,
      })
    openAt('/supplies/1')

    expect(await screen.findByText('Before you buy or use it')).toBeVisible()
    expect(screen.getByText('Out of stock')).toBeVisible()
    expect(screen.queryByText(/Suitable for/)).not.toBeInTheDocument()
    expect(screen.getByText('Kandy district')).toBeVisible()
    expect(screen.getByText(/has not added an address/)).toBeVisible()
  })

  it('has the warning in Sinhala', async () => {
    await act(() => i18n.changeLanguage('si'))
    openAt('/supplies/1')
    expect(await screen.findByText(/නිෂ්පාදන ලේබලයට අනුව/)).toBeVisible()
  })

  it('says when farmers cannot see the product any more', async () => {
    answer = () => Response.json({ status: 404 }, { status: 404 })
    openAt('/supplies/1')
    expect(await screen.findByText('This product is not available')).toBeVisible()
  })

  it('asks nothing for an address without a valid number', async () => {
    openAt('/supplies/x')
    expect(await screen.findByText('This product is not available')).toBeVisible()
    expect(asked).toEqual([])
  })

  it('can load again after an error', async () => {
    answer = () => Response.json({ status: 500 }, { status: 500 })
    openAt('/supplies/1')
    expect(await screen.findByText('The product could not be loaded')).toBeVisible()

    answer = () => Response.json(details)
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('heading', { level: 1, name: 'Test Fertilizer' })).toBeVisible()
  })
})
