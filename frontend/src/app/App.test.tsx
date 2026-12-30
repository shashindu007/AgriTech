import { QueryClientProvider } from '@tanstack/react-query'
import { act, cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { App } from './App'
import { useSessionStore } from '../stores/session'
import { createQueryClient } from './queryClient'
import { routes } from './router'
import { accessibilityProblems } from '../test/axe'

// Feature pages load data (for example /prices). The server answers with empty lists: no farms,
// plots, reminders, weather alerts or price alerts, and an empty page for everything else.
const LISTS = [
  '/api/farms/farms',
  '/api/farms/plots',
  '/api/crops/reminders',
  '/api/weather/alerts',
  '/api/prices/alerts',
]

beforeEach(() => {
  signInAs('FARMER')
  vi.stubGlobal(
    'fetch',
    vi.fn(async (path: string) =>
      LISTS.includes(String(path).split('?')[0])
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

/** Someone with these roles is signed in; made-up person (docs/rules/README.md) */
function signInAs(...roles: string[]) {
  useSessionStore.getState().signIn('token-1', { id: 1, fullName: 'Test Person', roles })
}

/** Opens the website at one address, without a real browser, and waits for the page's code */
async function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(
    <QueryClientProvider client={createQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  await waitFor(() => expect(router.state.initialized).toBe(true))
  // React draws the page a moment after the router is ready
  await act(async () => {})
  return router
}

const linkNames = (menu: HTMLElement) =>
  Array.from(menu.querySelectorAll('a')).map((link) => link.textContent)

/** The link with this text inside one menu */
const menuLink = (menu: HTMLElement, text: string) => within(menu).getByText(text).closest('a')

describe('Who may see what (ATC-009)', () => {
  it.each([
    ['FARMER', ['Home', 'My farm', 'Market', 'Prices', 'Weather', 'Guidance']],
    ['BUYER', ['Home', 'Market', 'Prices']],
    ['DEALER', ['Home', 'My shop', 'My products']],
    ['OFFICER', ['Home', 'Guidance']],
    ['ADMIN', ['Home', 'Market', 'Prices', 'Weather', 'Guidance', 'Admin']],
  ])('%s sees only the menus of that role', async (role, menu) => {
    signInAs(role)
    await renderAt('/')

    expect(linkNames(pcMenu())).toEqual(menu)
    expect(linkNames(phoneMenu()).at(-1)).toBe('Profile')
    expect(linkNames(phoneMenu()).length).toBeLessThanOrEqual(5)
  })

  it.each(['/', '/market', '/guidance'])(
    'someone who waits for approval sees the application instead of %s (ATC-008)',
    async (path) => {
      signInAs()
      const router = await renderAt(path)

      expect(
        await screen.findByRole('heading', { level: 1, name: 'My application' }),
      ).toBeInTheDocument()
      expect(router.state.location.pathname).toBe('/application')
    },
  )

  it.each([
    ['/farm', ['FARMER']],
    ['/farm/crops', ['FARMER']],
    ['/farm/reminders', ['FARMER']],
    ['/farm/costs', ['FARMER']],
    ['/farm/income', ['FARMER']],
    ['/market', ['FARMER', 'BUYER', 'ADMIN']],
    ['/market/listings', ['FARMER']],
    ['/market/listings/7', ['FARMER', 'BUYER', 'ADMIN']],
    ['/market/listings/7/offers', ['FARMER']],
    ['/market/orders', ['FARMER', 'BUYER']],
    ['/market/orders/7', ['FARMER', 'BUYER']],
    ['/prices', ['FARMER', 'BUYER', 'ADMIN']],
    ['/prices/alerts', ['FARMER']],
    ['/weather', ['FARMER', 'ADMIN']],
    ['/guidance', ['FARMER', 'OFFICER', 'ADMIN']],
    ['/guidance/mine', ['OFFICER']],
    ['/guidance/mine/new', ['OFFICER']],
    ['/supplies', ['FARMER', 'ADMIN']],
    ['/supplies/1', ['FARMER', 'ADMIN']],
    ['/supplies/orders', ['FARMER']],
    ['/supplies/orders/7', ['FARMER']],
    ['/shop', ['DEALER']],
    ['/shop/orders', ['DEALER']],
    ['/shop/orders/7', ['DEALER']],
    ['/shops/7', ['FARMER', 'BUYER', 'DEALER', 'OFFICER', 'ADMIN']],
    ['/admin', ['ADMIN']],
    ['/admin/master-lists', ['ADMIN']],
    ['/admin/trades', ['ADMIN']],
    ['/admin/prices', ['ADMIN']],
    ['/admin/weather', ['ADMIN']],
    ['/admin/guidance', ['ADMIN']],
    ['/admin/guidance/new', ['ADMIN']],
    ['/admin/announcements', ['ADMIN']],
    ['/admin/statistics', ['ADMIN']],
    ['/my-products', ['DEALER']],
    ['/announcements', ['FARMER', 'BUYER', 'DEALER', 'OFFICER', 'ADMIN']],
    ['/profile', ['FARMER', 'BUYER', 'DEALER', 'OFFICER', 'ADMIN']],
    ['/notifications', ['FARMER', 'BUYER', 'DEALER', 'OFFICER', 'ADMIN']],
    ['/application', ['FARMER', 'BUYER', 'DEALER', 'OFFICER', 'ADMIN']],
  ])('%s opens only for its roles', async (path, allowed) => {
    for (const role of ['FARMER', 'BUYER', 'DEALER', 'OFFICER', 'ADMIN']) {
      signInAs(role)
      await renderAt(path)
      const refused = screen.queryByText('Your account cannot use this page.') !== null
      expect(refused, `${role} at ${path}`).toBe(!allowed.includes(role))
      cleanup()
    }
  })

  it('asks a visitor to sign in, then opens the page they wanted', async () => {
    useSessionStore.getState().clear()
    const router = await renderAt('/prices?page=2')

    await waitFor(() => expect(router.state.location.pathname).toBe('/sign-in'))
    expect(linkNames(phoneMenu())).toEqual(['Home', 'Sign in'])

    act(() => signInAs('BUYER'))
    await waitFor(() => expect(router.state.location.pathname).toBe('/prices'))
    expect(router.state.location.search).toBe('?page=2')
  })

  it('leaves the marketplace terms open to everyone', async () => {
    useSessionStore.getState().clear()
    const router = await renderAt('/market/terms')

    expect(router.state.location.pathname).toBe('/market/terms')
  })

  it('waits while it is not known who is signed in', async () => {
    useSessionStore.setState({ status: 'checking', accessToken: null, user: null })
    const router = await renderAt('/farm')

    expect(router.state.location.pathname).toBe('/farm')
    expect(screen.getByText('One moment…')).toBeInTheDocument()
  })

  it('offers to try again without internet, and does not ask to sign in', async () => {
    useSessionStore.setState({ status: 'unreachable', accessToken: null, user: null })
    const router = await renderAt('/farm')
    vi.stubGlobal('fetch', async (path: string) =>
      String(path) === '/api/accounts/auth/refresh'
        ? Response.json({ accessToken: 'token-2', user: { id: 1, roles: ['FARMER'] } })
        : Response.json([]),
    )

    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'My farm' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/farm')
  })

  it('gives administrators a page with links to their pages', async () => {
    signInAs('ADMIN')
    await renderAt('/admin')

    expect(screen.getByRole('link', { name: 'Master lists' })).toHaveAttribute(
      'href',
      '/admin/master-lists',
    )
    expect(screen.getByRole('link', { name: 'Announcements' })).toHaveAttribute(
      'href',
      '/admin/announcements',
    )
  })
})

describe('App layout and pages', () => {
  it('starts the real app on the Home page', async () => {
    // With the same provider as in main.tsx
    render(
      <QueryClientProvider client={createQueryClient()}>
        <App />
      </QueryClientProvider>,
    )

    expect(screen.getByRole('heading', { level: 1, name: 'Home' })).toBeInTheDocument()
  })

  it('has the PC header menu from the Final UI', async () => {
    await renderAt('/')

    expect(linkNames(pcMenu())).toEqual([
      'Home',
      'My farm',
      'Market',
      'Prices',
      'Weather',
      'Guidance',
    ])
  })

  it('shows the phone menu with 5 items, and hides the PC menu on a phone', async () => {
    await renderAt('/')

    expect(linkNames(phoneMenu())).toEqual(['Home', 'Farm', 'Market', 'Prices', 'Profile'])
    expect(screen.queryByRole('navigation', { name: 'Main menu' })).not.toBeInTheDocument()
  })

  it('marks the current page in both menus', async () => {
    await renderAt('/prices')

    for (const menu of [pcMenu(), phoneMenu()]) {
      expect(menuLink(menu, 'Prices')).toHaveAttribute('aria-current', 'page')
      expect(menuLink(menu, 'Home')).not.toHaveAttribute('aria-current')
    }
    expect(screen.getByRole('heading', { level: 1, name: 'Reference prices' })).toBeInTheDocument()
  })

  it('moves to another page when a menu link is tapped', async () => {
    const router = await renderAt('/')

    await userEvent.click(within(phoneMenu()).getByRole('link', { name: 'Farm' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'My farm' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/farm')
  })

  it('opens the weather from Home, because the phone menu has no place for it', async () => {
    const router = await renderAt('/')

    await userEvent.click(screen.getByRole('link', { name: 'See the weather forecast' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/weather'))
  })

  it('has a skip link and a main area for keyboard users', async () => {
    await renderAt('/')

    expect(screen.getByRole('link', { name: 'Skip to the page' })).toHaveAttribute('href', '#main')
    expect(screen.getByRole('main')).toHaveAttribute('id', 'main')
  })

  it.each([
    ['FARMER', '/'],
    ['FARMER', '/farm'],
    ['FARMER', '/farm/crops'],
    ['FARMER', '/farm/reminders'],
    ['BUYER', '/market'],
    ['BUYER', '/market/terms'],
    ['DEALER', '/shop'],
    ['DEALER', '/shop/orders'],
    ['FARMER', '/supplies'],
    ['FARMER', '/supplies/orders'],
    ['FARMER', '/prices'],
    ['FARMER', '/prices/alerts'],
    ['FARMER', '/guidance'],
    ['ADMIN', '/admin'],
    // The pages of ATC-105
    ['FARMER', '/profile'],
    ['FARMER', '/farm/costs'],
    ['FARMER', '/farm/income'],
    ['FARMER', '/notifications'],
    ['DEALER', '/application'],
    ['DEALER', '/my-products'],
  ])('has no accessibility mistakes (%s, %s)', async (role, path) => {
    signInAs(role)
    await renderAt(path)
    await screen.findByRole('heading', { level: 1 })

    expect(await accessibilityProblems()).toEqual([])
  })

  it('moves the focus to a page that opens, and names the browser tab', async () => {
    await renderAt('/')
    expect(document.body).toHaveFocus()
    expect(document.title).toBe('Home · AgriTech Connect')

    await userEvent.click(menuLink(phoneMenu(), 'Prices')!)

    await waitFor(() => expect(screen.getByRole('main')).toHaveFocus())
    expect(document.title).toBe('Reference prices · AgriTech Connect')
  })

  it('keeps the focus when only the filters in the address change', async () => {
    const router = await renderAt('/market')
    const field = await screen.findByRole('searchbox')
    field.focus()

    await act(() => router.navigate('/market?page=2'))

    expect(field).toHaveFocus()
  })

  it('logo goes back to Home', async () => {
    const router = await renderAt('/market')

    await userEvent.click(screen.getByRole('link', { name: 'AgriTech Connect' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/'))
  })

  it('shows "Page not found" for an unknown address, inside the layout', async () => {
    await renderAt('/no-such-page')

    expect(screen.getByRole('heading', { level: 1, name: 'Page not found' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Go to Home' })).toHaveAttribute('href', '/')
    expect(phoneMenu()).toBeInTheDocument()
  })

  it('has the language switch in the header', async () => {
    await renderAt('/')

    const header = screen.getByRole('banner')
    expect(within(header).getByRole('group', { name: 'Language' })).toBeInTheDocument()
    expect(within(header).getByRole('button', { name: 'සිංහල' })).toBeInTheDocument()
  })
})
