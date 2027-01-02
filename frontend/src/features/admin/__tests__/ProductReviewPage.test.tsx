import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { ProductReviewItem } from '../api/productReviewQueries'
import { ProductReviewPage } from '../pages/ProductReviewPage'

// A made-up product
const spade: ProductReviewItem = {
  dealerName: 'Test Dealer',
  businessName: 'Test Agro',
  own: false,
  product: {
    id: 7,
    version: 3,
    dealerId: 5,
    name: 'Test Spade',
    brand: 'Test Brand',
    description: 'A made-up spade.',
    category: { nameEn: 'Tools' },
    packageSize: 1,
    packageUnit: { nameEn: 'Piece' },
    priceLkr: 1500.5,
    stockQty: 20,
    stockStatus: 'IN_STOCK',
    waitingSince: '2026-12-22T03:40:00Z',
    photoIds: [],
  },
}

const pageOf = (items: ProductReviewItem[], totalPages = items.length ? 1 : 0) => ({
  items,
  page: 0,
  size: 10,
  totalItems: items.length,
  totalPages,
})

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

const WAITING = '/api/admin/products?page=0'

let answers: Record<string, () => Response>
let posts: { path: string; body: unknown }[]

beforeEach(() => {
  posts = []
  answers = { [WAITING]: () => json(200, pageOf([spade])) }
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    if (init?.method === 'POST') {
      posts.push({ path, body: JSON.parse(String(init.body)) })
      return answers[path]?.() ?? new Response(null, { status: 204 })
    }
    return answers[path]?.() ?? json(404, { status: 404 })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function renderPage(address = '/admin/products') {
  render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <MemoryRouter initialEntries={[address]}>
        <ProductReviewPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const list = () => screen.findByRole('list', { name: 'Products' })
const click = async (name: string) => userEvent.click(await screen.findByRole('button', { name }))

describe('ProductReviewPage', () => {
  it('shows what the dealer wrote', async () => {
    renderPage()

    const products = await list()
    for (const text of ['Test Spade', 'Test Agro', 'Test Dealer', 'Test Brand', 'Tools']) {
      expect(within(products).getByText(text)).toBeInTheDocument()
    }
    expect(products).toHaveTextContent('1 Piece')
    expect(products).toHaveTextContent('1,500.50')
    expect(products).toHaveTextContent('In stock (20)')
    expect(products).toHaveTextContent('The dealer added no photos.')
    expect(products).not.toHaveTextContent('not verified')
  })

  it('approves only after a second tap, with the version on the screen', async () => {
    renderPage()

    await click('Approve')
    expect(await list()).toHaveTextContent('Approve Test Spade?')
    expect(posts).toHaveLength(0)

    await click('Yes, approve')
    expect(await screen.findByText('Test Spade is approved.')).toBeInTheDocument()
    expect(posts).toEqual([{ path: '/api/admin/products/7/approve', body: { version: 3 } }])
  })

  it('sends the checked crops, but only with a source', async () => {
    answers['/api/crops/crops'] = () =>
      json(200, [
        { id: 3, nameEn: 'Test beans' },
        { id: 8, nameEn: 'Test tomato' },
      ])
    renderPage()

    await click('Approve')
    await userEvent.click(await screen.findByRole('checkbox', { name: 'Test tomato' }))
    await click('Yes, approve')
    expect(await screen.findByText('Write where you checked this.')).toBeInTheDocument()
    expect(posts).toHaveLength(0)

    await userEvent.type(screen.getByLabelText('Where is this written?'), ' Test label ')
    await click('Yes, approve')
    expect(await screen.findByText('Test Spade is approved.')).toBeInTheDocument()
    expect(posts).toEqual([
      {
        path: '/api/admin/products/7/approve',
        body: { version: 3, cropIds: [8], cropSource: 'Test label' },
      },
    ])
  })

  it('can approve without crops when their list does not load', async () => {
    answers['/api/crops/crops'] = () => json(500, { status: 500 })
    renderPage()

    await click('Approve')
    expect(await screen.findByText(/You can approve without crops/)).toBeInTheDocument()
    await click('Yes, approve')
    expect(await screen.findByText('Test Spade is approved.')).toBeInTheDocument()
  })

  it('needs a reason to reject, and offers common ones', async () => {
    renderPage()

    await click('Reject')
    await click('Reject Test Spade')
    expect(await screen.findByText('Write the reason.')).toBeInTheDocument()
    expect(posts).toHaveLength(0)

    await click('This product is not permitted here.')
    await click('Reject Test Spade')
    expect(await screen.findByText('Test Spade is rejected.')).toBeInTheDocument()
    expect(posts).toEqual([
      {
        path: '/api/admin/products/7/reject',
        body: { version: 3, reason: 'This product is not permitted here.' },
      },
    ])
  })

  it.each([
    [409, 'This product changed or was decided already'],
    [500, 'The decision could not be saved'],
  ])('says what happened after an answer %i', async (status, text) => {
    answers['/api/admin/products/7/approve'] = () => json(status, { status })
    renderPage()

    await click('Approve')
    await click('Yes, approve')

    expect(await screen.findByText(text, { exact: false })).toBeInTheDocument()
  })

  it('leaves my own product to another administrator', async () => {
    answers[WAITING] = () => json(200, pageOf([{ ...spade, own: true }]))
    renderPage()

    expect(await list()).toHaveTextContent('Another administrator has to decide it.')
    expect(screen.queryByRole('button', { name: 'Approve' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Reject' })).not.toBeInTheDocument()
  })

  it('warns when the dealer is not verified now', async () => {
    answers[WAITING] = () => json(200, pageOf([{ ...spade, businessName: undefined }]))
    renderPage()

    expect(await list()).toHaveTextContent('This dealer is not verified now.')
  })

  it('says when nothing waits', async () => {
    answers[WAITING] = () => json(200, pageOf([]))
    renderPage()

    expect(await screen.findByText('No products are waiting')).toBeInTheDocument()
  })

  it('goes to the last page when this one is gone', async () => {
    answers['/api/admin/products?page=1'] = () => json(200, pageOf([], 1))
    renderPage('/admin/products?page=2')

    expect(await list()).toHaveTextContent('Test Spade')
  })

  it('can load again after an error', async () => {
    answers[WAITING] = () => json(500, { status: 500 })
    renderPage()
    expect(await screen.findByText('The products could not be loaded.')).toBeInTheDocument()

    answers[WAITING] = () => json(200, pageOf([spade]))
    await click('Try again')
    expect(await list()).toHaveTextContent('Test Spade')
  })
})
