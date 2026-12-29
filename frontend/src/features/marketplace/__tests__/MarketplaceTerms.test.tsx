import { QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, within } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createQueryClient } from '../../../app/queryClient'
import { routes } from '../../../app/router'
import { usePreferencesStore } from '../../../stores/preferences'
import { MarketplaceTermsNotice } from '../components/MarketplaceTermsNotice'
import { MarketplaceTermsPage } from '../pages/MarketplaceTermsPage'

// The test browser (jsdom) cannot scroll, so record the calls instead
const scrollIntoView = vi.fn()

beforeEach(() => {
  Element.prototype.scrollIntoView = scrollIntoView
})

afterEach(() => {
  scrollIntoView.mockClear()
})

/** A tiny website: an offer screen that shows the notice, and the terms page. */
function renderNoticeOnOfferScreen(address = '/offer') {
  const router = createMemoryRouter(
    [
      { path: '/offer', element: <MarketplaceTermsNotice /> },
      { path: '/market/terms', element: <MarketplaceTermsPage /> },
    ],
    { initialEntries: [address] },
  )
  render(<RouterProvider router={router} />)
}

function renderTermsPage() {
  const router = createMemoryRouter([{ path: '/', element: <MarketplaceTermsPage /> }])
  render(<RouterProvider router={router} />)
}

describe('MarketplaceTermsPage (ATC-068)', () => {
  it('says offers are commercial offers, not an auction guarantee', () => {
    renderTermsPage()

    expect(screen.getByRole('heading', { level: 1, name: 'Marketplace terms' })).toBeInTheDocument()
    expect(
      screen.getByRole('heading', { name: 'Offers are commercial offers' }),
    ).toBeInTheDocument()
    expect(screen.getByText(/not an auction/)).toBeInTheDocument()
    expect(screen.getByText(/a sale is not guaranteed/)).toBeInTheDocument()
  })

  it('says the platform does not handle delivery or guarantee payment in Release 1', () => {
    renderTermsPage()

    const section = screen
      .getByRole('heading', { name: 'What the platform does not do (Release 1)' })
      .closest('section')!
    expect(within(section).getByText(/does not collect or deliver produce/)).toBeInTheDocument()
    expect(within(section).getByText(/does not guarantee payment/)).toBeInTheDocument()
  })

  it('explains how to report a problem, in steps', () => {
    renderTermsPage()

    const section = screen
      .getByRole('heading', { name: 'How to report a problem' })
      .closest('section')!
    expect(section).toHaveAttribute('id', 'report')
    expect(within(section).getAllByRole('listitem')).toHaveLength(4)
    expect(within(section).getByText(/An administrator reviews each report/)).toBeInTheDocument()
  })

  it('shows the terms in Sinhala', () => {
    renderTermsPage()

    act(() => usePreferencesStore.setState({ language: 'si' }))

    expect(screen.getByRole('heading', { level: 1, name: 'වෙළඳපොළ කොන්දේසි' })).toBeInTheDocument()
  })
})

describe('MarketplaceTermsNotice (ATC-068)', () => {
  it('shows the terms in short with links to the full terms and the report section', () => {
    renderNoticeOnOfferScreen()

    expect(screen.getByRole('heading', { name: 'Before you continue' })).toBeInTheDocument()
    expect(screen.getByText(/commercial offer, not an auction/)).toBeInTheDocument()
    expect(screen.getByText(/does not deliver produce or guarantee payment/)).toBeInTheDocument()
    const terms = screen.getByRole('link', {
      name: 'Read the full marketplace terms (opens in a new tab)',
    })
    const report = screen.getByRole('link', {
      name: 'How to report a problem (opens in a new tab)',
    })
    expect(terms).toHaveAttribute('href', '/market/terms')
    expect(report).toHaveAttribute('href', '/market/terms#report')
    // In the same tab, a form around the notice would lose what the user typed
    expect(terms).toHaveAttribute('target', '_blank')
    expect(report).toHaveAttribute('target', '_blank')
  })

  it('leads to the report section of the terms page', () => {
    renderNoticeOnOfferScreen('/market/terms#report')

    const section = screen
      .getByRole('heading', { name: 'How to report a problem' })
      .closest('section')
    expect(scrollIntoView).toHaveBeenCalledTimes(1)
    expect(scrollIntoView.mock.contexts[0]).toBe(section)
  })
})

describe('terms address', () => {
  it('opens the terms page at /market/terms inside the normal layout', async () => {
    const router = createMemoryRouter(routes, { initialEntries: ['/market/terms'] })
    render(
      <QueryClientProvider client={createQueryClient()}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    )

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Marketplace terms' }),
    ).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Menu' })).toBeInTheDocument()
  })
})
