import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { routes } from '../router'
import { ErrorPage } from './ErrorPage'

/** A page that crashes while it renders, like a real bug would */
function BrokenPage(): never {
  throw new Error('Crash for 0771234567')
}

function renderBrokenPage() {
  const router = createMemoryRouter([
    { path: '/', element: <BrokenPage />, errorElement: <ErrorPage /> },
  ])
  render(<RouterProvider router={router} />)
}

beforeEach(() => {
  // React prints caught errors in the console; keep the test output clean
  vi.spyOn(console, 'error').mockImplementation(() => {})
  vi.spyOn(console, 'warn').mockImplementation(() => {})
})

afterEach(() => {
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

describe('ErrorPage', () => {
  it('shows a friendly message instead of a blank screen', () => {
    renderBrokenPage()

    expect(screen.getByRole('heading', { name: 'Something went wrong' })).toBeInTheDocument()
    expect(
      screen.getByText('This page stopped working. Reload the page, or go back to Home.'),
    ).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Go to Home' })).toHaveAttribute('href', '/')
  })

  it('never shows the error itself to the user', () => {
    renderBrokenPage()

    expect(screen.queryByText(/0771234567/)).not.toBeInTheDocument()
  })

  it('reloads the page with the button', async () => {
    const reload = vi.fn()
    vi.stubGlobal('location', { ...globalThis.location, reload })
    renderBrokenPage()

    await userEvent.click(screen.getByRole('button', { name: 'Reload page' }))

    expect(reload).toHaveBeenCalledOnce()
  })
})

describe('routes', () => {
  it('catch errors in the layout and in every page', () => {
    const [layout] = routes
    const [pages] = layout.children ?? []

    expect(layout.errorElement).toEqual(<ErrorPage />)
    expect(pages.errorElement).toEqual(<ErrorPage />)
  })
})
