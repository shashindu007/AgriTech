import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { App } from './App'
import { createQueryClient } from './queryClient'
import { routes } from './router'

// Feature pages load data (for example /prices). The server answers with empty lists: no farms
// or plots for /farm, an empty page for everything else.
beforeEach(() => {
  vi.stubGlobal(
    'fetch',
    vi.fn(async (path: string) =>
      ['/api/farms/farms', '/api/farms/plots'].includes(String(path))
        ? Response.json([])
        : Response.json({ items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 }),
    ),
  )
})

afterEach(() => {
  vi.unstubAllGlobals()
})

// The test browser (jsdom) acts like a phone-sized screen, so the CSS hides the PC header
// menu there, as it should. A hidden element has no accessible name, so the PC menu is
// found by its label and its links by their text.
const pcMenu = () => screen.getByLabelText('Main menu', { selector: 'nav' })
const phoneMenu = () => screen.getByRole('navigation', { name: 'Menu' })

/** Opens the website at one address, without a real browser */
function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(
    <QueryClientProvider client={createQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

const linkNames = (menu: HTMLElement) =>
  Array.from(menu.querySelectorAll('a')).map((link) => link.textContent)

/** The link with this text inside one menu */
const menuLink = (menu: HTMLElement, text: string) => within(menu).getByText(text).closest('a')

describe('App layout and pages', () => {
  it('starts the real app on the Home page', () => {
    render(<App />)

    expect(screen.getByRole('heading', { level: 1, name: 'Home' })).toBeInTheDocument()
  })

  it('has the PC header menu from the Final UI', () => {
    renderAt('/')

    expect(linkNames(pcMenu())).toEqual([
      'Home',
      'My farm',
      'Market',
      'Prices',
      'Weather',
      'Guidance',
    ])
  })

  it('shows the phone menu with 5 items, and hides the PC menu on a phone', () => {
    renderAt('/')

    expect(linkNames(phoneMenu())).toEqual(['Home', 'Farm', 'Market', 'Prices', 'Profile'])
    expect(screen.queryByRole('navigation', { name: 'Main menu' })).not.toBeInTheDocument()
  })

  it('marks the current page in both menus', () => {
    renderAt('/prices')

    for (const menu of [pcMenu(), phoneMenu()]) {
      expect(menuLink(menu, 'Prices')).toHaveAttribute('aria-current', 'page')
      expect(menuLink(menu, 'Home')).not.toHaveAttribute('aria-current')
    }
    expect(screen.getByRole('heading', { level: 1, name: 'Reference prices' })).toBeInTheDocument()
  })

  it('moves to another page when a menu link is tapped', async () => {
    const router = renderAt('/')

    await userEvent.click(within(phoneMenu()).getByRole('link', { name: 'Farm' }))

    expect(router.state.location.pathname).toBe('/farm')
    expect(screen.getByRole('heading', { level: 1, name: 'My farm' })).toBeInTheDocument()
  })

  it('opens the weather from Home, because the phone menu has no place for it', async () => {
    const router = renderAt('/')

    await userEvent.click(screen.getByRole('link', { name: 'See the weather forecast' }))

    expect(router.state.location.pathname).toBe('/weather')
  })

  it('has a skip link and a main area for keyboard users', () => {
    renderAt('/')

    expect(screen.getByRole('link', { name: 'Skip to the page' })).toHaveAttribute('href', '#main')
    expect(screen.getByRole('main')).toHaveAttribute('id', 'main')
  })

  it('logo goes back to Home', async () => {
    const router = renderAt('/market')

    await userEvent.click(screen.getByRole('link', { name: 'AgriTech Connect' }))

    expect(router.state.location.pathname).toBe('/')
  })

  it('shows "Page not found" for an unknown address, inside the layout', () => {
    renderAt('/no-such-page')

    expect(screen.getByRole('heading', { level: 1, name: 'Page not found' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Go to Home' })).toHaveAttribute('href', '/')
    expect(phoneMenu()).toBeInTheDocument()
  })

  it('has the language switch in the header', () => {
    renderAt('/')

    const header = screen.getByRole('banner')
    expect(within(header).getByRole('group', { name: 'Language' })).toBeInTheDocument()
    expect(within(header).getByRole('button', { name: 'සිංහල' })).toBeInTheDocument()
  })
})
