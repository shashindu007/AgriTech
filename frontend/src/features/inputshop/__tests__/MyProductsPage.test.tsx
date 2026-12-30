import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { accessibilityProblems } from '../../../test/axe'
import { productRoutes } from '..'
import type { Product, ProductInput } from '../api/products'

// Made-up products and prices only (docs/rules/README.md)
const spade: Product = {
  id: 1,
  categoryId: 4,
  category: { nameEn: 'Tools' },
  name: 'Test Spade',
  brand: 'Test Brand',
  description: 'A made-up spade.',
  packageSize: 1,
  packageUnitId: 9,
  packageUnit: { nameEn: 'Piece' },
  priceLkr: 1500,
  stockQty: 20,
  stockStatus: 'IN_STOCK',
  status: 'ACTIVE',
  version: 3,
  photoIds: [],
}
const categories = [
  { id: 1, name: { nameEn: 'Seeds' } },
  { id: 4, name: { nameEn: 'Tools' } },
]
const units = [
  { id: 1, kind: 'AREA', nameEn: 'Acre', active: true },
  { id: 5, kind: 'WEIGHT', nameEn: 'Kilogram', active: true },
  { id: 9, kind: 'COUNT', nameEn: 'Piece', active: true },
]

const json = (status: number, body: unknown) => Response.json(body, { status })

let products: Product[]
let sent: { method: string; path: string; body: ProductInput }[]
/** Status codes of answers that fail, by path */
let failing: Record<string, number>
let finishUpload: (answer: Response) => void

beforeEach(() => {
  products = [spade]
  sent = []
  failing = {}
  finishUpload = () => {}
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    const path = new URL(url, 'http://localhost').pathname
    const method = init?.method ?? 'GET'
    // A slow connection: the upload waits until the test ends it
    if (path === '/api/shared/files') {
      return new Promise<Response>((done) => (finishUpload = done))
    }
    if (method === 'POST' || method === 'PUT') {
      const body = JSON.parse(String(init?.body)) as ProductInput
      sent.push({ method, path, body })
    }
    const status = failing[path]
    if (status) return json(status, { status })
    if (path === '/api/inputshop/products/mine') return json(200, products)
    if (path === '/api/inputshop/product-categories') return json(200, categories)
    if (path === '/api/shared/units') return json(200, units)
    return json(200, spade)
  })
})

afterEach(() => vi.unstubAllGlobals())

function showPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(productRoutes, { initialEntries: ['/my-products'] })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

const click = async (name: string) => userEvent.click(await screen.findByRole('button', { name }))
const type = (label: string | RegExp, text: string) =>
  userEvent.type(screen.getByLabelText(label), text)
const choose = (label: string, option: string) =>
  userEvent.selectOptions(screen.getByLabelText(label), option)

describe('My products (ATC-078)', () => {
  it('shows my products with package, price, stock and status', async () => {
    showPage()

    expect(await screen.findByRole('heading', { name: 'Test Spade' })).toBeVisible()
    for (const text of ['Tools · Test Brand', '1 Piece', 'Rs 1,500', 'In stock (20)', 'Approved']) {
      expect(screen.getByText(text)).toBeVisible()
    }
  })

  it('says that a product waits for an administrator', async () => {
    products = [{ ...spade, status: 'PENDING_REVIEW', stockQty: 0, stockStatus: 'OUT' }]
    showPage()

    expect(await screen.findByText('Pending review')).toBeVisible()
    expect(screen.getByText(/Farmers cannot see it yet/)).toBeVisible()
    expect(screen.getByText('Out of stock')).toBeVisible()
  })

  it('adds a product', async () => {
    products = []
    showPage()
    await click('Add a product')
    await screen.findByLabelText('Category')
    expect(await accessibilityProblems()).toEqual([])
    expect(within(screen.getByLabelText('Unit of the package')).queryByText('Acre')).toBeNull()

    await choose('Category', 'Seeds')
    await type('Name of the product', ' Test Beans ')
    await type('Package size', '2.5')
    await choose('Unit of the package', 'Kilogram')
    await type('Price for one package (Rs)', '450.50')
    await type('Packages in stock', '12')
    await type('Description', 'Made-up seeds.')
    await click('Save product')

    expect(await screen.findByText('Your product is saved.')).toBeVisible()
    expect(sent).toEqual([
      {
        method: 'POST',
        path: '/api/inputshop/products',
        body: {
          categoryId: 1,
          name: 'Test Beans',
          brand: null,
          description: 'Made-up seeds.',
          packageSize: 2.5,
          packageUnitId: 5,
          priceLkr: 450.5,
          stockStatus: 'IN_STOCK',
          stockQty: 12,
          photoIds: [],
          version: null,
        },
      },
    ])
  })

  it('says how to fix an empty form and sends nothing', async () => {
    products = []
    showPage()
    await click('Add a product')
    await screen.findByLabelText('Category')
    await click('Save product')

    for (const text of [
      'Choose a category.',
      'Enter the name of the product.',
      'Enter the package size.',
      'Choose the unit of the package.',
      'Enter the price.',
      /Enter a whole number from 1/,
      'Write a few words about the product.',
    ]) {
      expect(await screen.findByText(text)).toBeVisible()
    }
    expect(sent).toEqual([])
  })

  it('does not take half a piece', async () => {
    showPage()
    await click('Change Test Spade')
    await screen.findByLabelText('Category')
    await type('Package size', '.5')
    await click('Save product')

    expect(await screen.findByText('Enter a whole number of pieces.')).toBeVisible()
    expect(sent).toEqual([])
  })

  it('changes a product, and out of stock means 0 packages', async () => {
    showPage()
    await click('Change Test Spade')
    expect(await screen.findByText(/checks the product again/)).toBeVisible()
    expect(screen.getByLabelText('Category')).toHaveDisplayValue('Tools')
    expect(screen.getByLabelText('Unit of the package')).toHaveDisplayValue('Piece')

    await choose('Stock', 'Out of stock')
    expect(screen.queryByLabelText('Packages in stock')).not.toBeInTheDocument()
    await click('Save product')

    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0]).toMatchObject({
      method: 'PUT',
      path: '/api/inputshop/products/1',
      body: { name: 'Test Spade', stockStatus: 'OUT', stockQty: 0, version: 3 },
    })
  })

  it.each([
    [400, /Check the fields and photos/],
    [403, /Only verified dealers/],
    [404, /no longer there/],
    [409, /changed in the meantime/],
    [500, /could not be saved/],
  ])('keeps the form and explains an answer of %s', async (status, text) => {
    failing['/api/inputshop/products/1'] = status
    showPage()
    await click('Change Test Spade')
    await screen.findByLabelText('Category')
    await click('Save product')

    expect(await screen.findByText(text)).toBeVisible()
    expect(screen.getByLabelText('Name of the product')).toHaveValue('Test Spade')
  })

  it('cannot save while a photo is being sent, and then sends its ID', async () => {
    showPage()
    await click('Change Test Spade')
    await screen.findByLabelText('Category')
    await userEvent.upload(
      screen.getByLabelText(/Photos of the product/, { selector: 'input' }),
      new File(['photo'], 'spade.jpg', { type: 'image/jpeg' }),
    )
    expect(screen.getByRole('button', { name: 'Save product' })).toBeDisabled()

    finishUpload(json(201, { fileId: 31 }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Save product' })).toBeEnabled())
    await click('Save product')

    await waitFor(() => expect(sent[0]?.body.photoIds).toEqual([31]))
  })

  it('closes the form without saving', async () => {
    showPage()
    await click('Change Test Spade')
    await screen.findByLabelText('Category')
    await click('Cancel')

    expect(await screen.findByRole('button', { name: 'Change Test Spade' })).toBeVisible()
    expect(sent).toEqual([])
  })

  it('changes only the price and stock (ATC-079)', async () => {
    showPage()
    await click('Change the price and stock of Test Spade')
    expect(await screen.findByText(/Orders you already received keep their price/)).toBeVisible()
    expect(screen.queryByLabelText('Category')).not.toBeInTheDocument()
    expect(await accessibilityProblems()).toEqual([])

    await userEvent.clear(screen.getByLabelText('Price for one package (Rs)'))
    await type('Price for one package (Rs)', '1750.25')
    await choose('Stock', 'Low stock')
    await userEvent.clear(screen.getByLabelText('Packages in stock'))
    await type('Packages in stock', '3')
    await click('Save price and stock')

    expect(await screen.findByText('Your product is saved.')).toBeVisible()
    expect(sent).toEqual([
      {
        method: 'PUT',
        path: '/api/inputshop/products/1/stock-and-price',
        body: { priceLkr: 1750.25, stockStatus: 'LOW', stockQty: 3, version: 3 },
      },
    ])
  })

  it('sends 0 packages when the product is out of stock, and says what that means', async () => {
    showPage()
    await click('Change the price and stock of Test Spade')
    await choose('Stock', 'Out of stock')
    expect(screen.getByText(/they cannot order it/)).toBeVisible()
    await click('Save price and stock')

    await waitFor(() => expect(sent[0]?.body).toMatchObject({ stockStatus: 'OUT', stockQty: 0 }))
  })

  it('does not send a wrong price or stock', async () => {
    showPage()
    await click('Change the price and stock of Test Spade')
    await userEvent.clear(screen.getByLabelText('Price for one package (Rs)'))
    await userEvent.clear(screen.getByLabelText('Packages in stock'))
    await click('Save price and stock')

    expect(await screen.findByText('Enter the price.')).toBeVisible()
    expect(screen.getByText(/Enter a whole number from 1/)).toBeVisible()
    expect(sent).toEqual([])
  })

  it('keeps the price form when the product changed in the meantime', async () => {
    failing['/api/inputshop/products/1/stock-and-price'] = 409
    showPage()
    await click('Change the price and stock of Test Spade')
    await click('Save price and stock')

    expect(await screen.findByText(/changed in the meantime/)).toBeVisible()
    expect(screen.getByLabelText('Price for one package (Rs)')).toHaveValue('1500')
  })

  it('says that farmers cannot order an approved product that is out of stock', async () => {
    products = [{ ...spade, stockQty: 0, stockStatus: 'OUT' }]
    showPage()

    expect(await screen.findByText(/out of stock and cannot order it/)).toBeVisible()
  })

  it('offers to load the lists of the form again', async () => {
    failing['/api/inputshop/product-categories'] = 500
    showPage()
    await click('Change Test Spade')
    expect(await screen.findByText(/categories or units could not be loaded/)).toBeVisible()

    failing = {}
    await click('Try again')

    expect(await screen.findByLabelText('Category')).toHaveDisplayValue('Tools')
  })

  it('offers to load the products again', async () => {
    failing['/api/inputshop/products/mine'] = 500
    showPage()
    expect(await screen.findByText('Your products could not be loaded')).toBeVisible()

    failing = {}
    await click('Try again')

    expect(await screen.findByRole('heading', { name: 'Test Spade' })).toBeVisible()
  })

  it('tells a user who is not a dealer', async () => {
    failing['/api/inputshop/products/mine'] = 403
    showPage()

    expect(await screen.findByText('This page is for agro-dealers')).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Add a product' })).not.toBeInTheDocument()
  })
})
