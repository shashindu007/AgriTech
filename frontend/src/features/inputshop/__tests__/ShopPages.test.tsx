import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import { useSessionStore } from '../../../stores/session'
import { accessibilityProblems } from '../../../test/axe'
import { dealerRoutes, shopRoutes } from '..'
import type { MyShop, ShopDetails } from '../api/shop'

const MINE = '/api/inputshop/dealer-profile'

// A made-up dealer only (docs/rules/README.md)
const business = {
  name: 'Test Agro',
  district: { nameEn: 'Matale', nameSi: 'මාතලේ', nameTa: '' },
}

const shop: ShopDetails = {
  description: 'Seeds and tools.\nWe deliver.',
  address: '12 Test Street, Test Town',
  phone: '+94771234567',
  openingHours: 'Monday to Saturday, 8 to 5',
}

let mine: MyShop
let sent: ShopDetails[]
/** The answer to saving; the saved shop when not set */
let saveAnswer: (() => Response) | undefined
/** The answer to loading; the shop when not set */
let loadAnswer: (() => Response) | undefined

const json = (status: number, body: unknown) => Response.json(body, { status })

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn())
  mine = { business, shop: null as never }
  sent = []
  saveAnswer = undefined
  loadAnswer = undefined
  useSessionStore
    .getState()
    .signIn('token-1', { id: 7, fullName: 'Test Dealer', roles: ['DEALER'] })
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    if (init?.method === 'PUT') {
      const details = JSON.parse(String(init.body)) as ShopDetails
      sent.push(details)
      if (saveAnswer) return saveAnswer()
      mine = { ...mine, shop: { ...details, phone: '+94771234567' } }
      return json(200, mine)
    }
    if (loadAnswer) return loadAnswer()
    if (path === MINE) return json(200, mine)
    return path === '/api/inputshop/dealers/7'
      ? json(200, { dealerId: 7, business, shop })
      : json(404, { status: 404, code: 'NOT_FOUND' })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  usePreferencesStore.setState({ language: 'en' })
})

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([...dealerRoutes, ...shopRoutes], { initialEntries: [path] })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

const saveShop = () => userEvent.click(screen.getByRole('button', { name: 'Save my shop' }))

describe('My shop (ATC-077)', () => {
  it('starts with the form, saves it and shows the shop as farmers see it', async () => {
    renderAt('/shop')

    expect(
      await screen.findByRole('heading', { name: 'Tell farmers about your shop' }),
    ).toBeVisible()
    expect(screen.getByText(/Farmers see everything you write here/)).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Cancel' })).not.toBeInTheDocument()
    expect(await accessibilityProblems()).toEqual([])
    await userEvent.type(
      screen.getByLabelText('Address of the shop'),
      ' 12 Test Street, Test Town ',
    )
    await userEvent.type(screen.getByLabelText('Phone number for customers'), '077 123 4567')
    await saveShop()

    expect(await screen.findByText('Your shop is saved. Farmers can see it now.')).toBeVisible()
    expect(window.scrollTo).toHaveBeenCalledWith({ top: 0 })
    expect(sent).toEqual([
      {
        description: null,
        address: '12 Test Street, Test Town',
        phone: '077 123 4567',
        openingHours: null,
      },
    ])
    expect(screen.getByRole('heading', { name: 'Test Agro' })).toBeVisible()
    expect(screen.getByText('Verified dealer')).toBeVisible()
    expect(screen.getByRole('link', { name: '077 123 4567' })).toHaveAttribute(
      'href',
      'tel:+94771234567',
    )
    expect(screen.getByRole('link', { name: 'See it as farmers do' })).toHaveAttribute(
      'href',
      '/shops/7',
    )
    expect(document.body).not.toHaveFocus()
    expect(await accessibilityProblems()).toEqual([])
  })

  it('changes a saved shop, with everything filled in', async () => {
    mine = { business, shop: { ...shop, location: { latitude: 7.2917, longitude: 80.6417 } } }
    renderAt('/shop')

    await userEvent.click(await screen.findByRole('button', { name: 'Change my shop' }))
    expect(screen.getByLabelText('Address of the shop')).toHaveValue('12 Test Street, Test Town')
    expect(screen.getByLabelText('Phone number for customers')).toHaveValue('077 123 4567')
    expect(screen.getByLabelText('Latitude')).toHaveValue('7.2917')
    await userEvent.click(screen.getByRole('button', { name: 'Remove the place' }))
    await userEvent.clear(screen.getByLabelText('Opening hours (optional)'))
    await saveShop()

    await screen.findByText('Your shop is saved. Farmers can see it now.')
    expect(sent[0]).toEqual({
      description: 'Seeds and tools.\nWe deliver.',
      address: '12 Test Street, Test Town',
      phone: '077 123 4567',
      openingHours: null,
    })
  })

  it('goes back without saving', async () => {
    mine = { business, shop }
    renderAt('/shop')

    await userEvent.click(await screen.findByRole('button', { name: 'Change my shop' }))
    await userEvent.type(screen.getByLabelText('Address of the shop'), ' changed')
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(screen.getByText('12 Test Street, Test Town')).toBeVisible()
    expect(document.activeElement).toContainElement(
      screen.getByRole('button', { name: 'Change my shop' }),
    )
    expect(sent).toEqual([])
  })

  it('says how to fix each field before sending anything', async () => {
    renderAt('/shop')
    await userEvent.type(await screen.findByLabelText('Phone number for customers'), '12345')
    await userEvent.type(screen.getByLabelText('Latitude'), '80.6')
    await saveShop()

    expect(await screen.findByText('Enter the address of the shop.')).toBeVisible()
    expect(screen.getByText('Enter a phone number like 077 123 4567.')).toBeVisible()
    expect(screen.getByText('Enter a latitude in Sri Lanka, from 5.8 to 9.95.')).toBeVisible()
    expect(screen.getByText('Enter both numbers, or remove the place.')).toBeVisible()
    expect(screen.getByLabelText('Address of the shop')).toHaveFocus()
    expect(sent).toEqual([])
  })

  it('marks the field the server refused, and keeps the text when the server is down', async () => {
    mine = { business, shop }
    renderAt('/shop')
    await userEvent.click(await screen.findByRole('button', { name: 'Change my shop' }))

    saveAnswer = () => json(500, { status: 500 })
    await saveShop()
    expect(await screen.findByRole('alert')).toHaveTextContent('Your shop was not saved.')

    saveAnswer = () =>
      json(400, { code: 'VALIDATION_FAILED', errors: [{ field: 'location.longitude' }] })
    await saveShop()
    await waitFor(() => expect(screen.getByLabelText('Longitude')).toBeInvalid())
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByLabelText('Address of the shop')).toHaveValue('12 Test Street, Test Town')
  })

  it('says that farmers do not see the shop before the business is approved', async () => {
    mine = { business: null as never, shop }
    renderAt('/shop')

    expect(await screen.findByText('Farmers do not see your shop yet')).toBeVisible()
    expect(screen.getByRole('link', { name: 'Open my application' })).toHaveAttribute(
      'href',
      '/application',
    )
    expect(screen.getByText('Your business name')).toBeVisible()
    expect(screen.queryByText('Verified dealer')).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'See it as farmers do' })).not.toBeInTheDocument()
  })

  it('offers to try again when the shop could not be loaded', async () => {
    loadAnswer = () => json(500, { status: 500 })
    mine = { business, shop }
    renderAt('/shop')
    const problem = within(await screen.findByRole('alert'))
    loadAnswer = undefined

    await userEvent.click(problem.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByText('12 Test Street, Test Town')).toBeVisible()
  })
})

describe('Shop of a dealer (ATC-077)', () => {
  it('shows a farmer the public details in their language', async () => {
    usePreferencesStore.setState({ language: 'si' })
    renderAt('/shops/7')

    expect(await screen.findByRole('heading', { name: 'Test Agro' })).toBeVisible()
    expect(screen.getByText('මාතලේ දිස්ත්‍රික්කය')).toBeVisible()
    expect(screen.getByText(/We deliver/)).toBeVisible()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
    expect(await accessibilityProblems()).toEqual([])
  })

  it('says so when there is no such shop', async () => {
    renderAt('/shops/99')

    expect(await screen.findByText('This shop is not here')).toBeVisible()
  })

  it('offers to try again when the shop could not be loaded', async () => {
    loadAnswer = () => json(500, { status: 500 })
    renderAt('/shops/7')
    const again = await screen.findByRole('button', { name: 'Try again' })
    loadAnswer = undefined

    await userEvent.click(again)

    expect(await screen.findByRole('heading', { name: 'Test Agro' })).toBeVisible()
  })
})
