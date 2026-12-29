import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { comeBack } from '../../../test/comeBack'
import type { PriceList } from '../api/queries'
import { HomePrices } from '../components/HomePrices'

// Made-up price
const prices: PriceList = {
  items: [{ id: 1, crop: { id: 3, nameEn: 'Test beans' }, reportDate: '2026-10-14' }],
  totalPages: 1,
}

let status: number

function renderCard() {
  vi.stubGlobal('fetch', async () => Response.json(status === 200 ? prices : {}, { status }))
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <HomePrices />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('Prices on Home (ATC-103)', () => {
  it('keeps the prices when a reload fails, and says that they may be old', async () => {
    status = 200
    renderCard()
    await screen.findByText('Test beans')

    status = 503
    comeBack()

    expect(await screen.findByText('This may be out of date')).toBeInTheDocument()
    expect(screen.getByText('Test beans')).toBeInTheDocument()
    expect(screen.queryByText('Prices could not be loaded')).not.toBeInTheDocument()
  })

  it('says that they could not be loaded when there is nothing to show', async () => {
    status = 503
    renderCard()

    expect(await screen.findByRole('alert')).toHaveTextContent('Prices could not be loaded')
  })
})
