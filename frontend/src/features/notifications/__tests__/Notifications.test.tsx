import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, Outlet, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import { comeBack } from '../../../test/comeBack'
import { accessibilityProblems } from '../../../test/axe'
import { useSessionStore } from '../../../stores/session'
import { NotificationBell, notificationsRoutes } from '..'
import type { Notification } from '../api/notifications'

const URL = '/api/notifications/notifications'

const reminder: Notification = {
  id: 8,
  type: 'CROP_REMINDER',
  params: { work: 'WATERING', dueAt: '2026-01-10T00:30:00Z', cropEn: 'Beans', cropSi: 'බෝංචි' },
  link: '/farm/reminders?reminder=3',
  createdAt: '2026-01-10T00:30:00Z',
  read: false,
}

const refusal: Notification = {
  id: 5,
  type: 'VERIFICATION_RESULT',
  params: { role: 'DEALER', result: 'REJECTED', reason: 'Number not found' },
  link: '/application',
  createdAt: '2026-01-09T05:00:00Z',
  read: true,
}

let items: Notification[]
let unread: number
let totalPages: number
let status: number
let requests: string[]

beforeEach(() => {
  items = [reminder, refusal]
  unread = 1
  totalPages = 1
  status = 200
  requests = []
  useSessionStore
    .getState()
    .signIn('token-1', { id: 1, fullName: 'Test Person', roles: ['FARMER'] })
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const address = String(path)
    if (init?.method === 'POST') {
      requests.push(address)
      unread = 0
      items = items.map((item) => ({ ...item, read: true }))
      return Response.json({ unread }, { status })
    }
    if (address === `${URL}/unread-count`) return Response.json({ unread })
    if (address.startsWith(`${URL}?page=1`)) {
      return Response.json({ items: [{ ...refusal, id: 1, params: {} }], page: 1, totalPages })
    }
    return Response.json({ items, page: 0, totalPages }, { status })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  act(() => usePreferencesStore.setState({ language: 'en' }))
})

function renderAt(path: string) {
  const router = createMemoryRouter(
    [
      {
        element: (
          <>
            <NotificationBell />
            <Outlet />
          </>
        ),
        children: [...notificationsRoutes, { path: '*', element: <p>Another page</p> }],
      },
    ],
    { initialEntries: [path] },
  )
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

describe('Notification bell (ATC-085)', () => {
  it('shows how many are unread and opens the list', async () => {
    unread = 3
    const router = renderAt('/')

    const bell = await screen.findByRole('link', { name: 'Notifications, 3 unread' })
    expect(bell).toHaveTextContent('3')
    await userEvent.click(bell)

    await waitFor(() => expect(router.state.location.pathname).toBe('/notifications'))
  })

  it('does not count beyond 99', async () => {
    unread = 250
    renderAt('/')

    expect(await screen.findByText('99+')).toBeInTheDocument()
  })

  it('is not there for someone who is not signed in', () => {
    useSessionStore.getState().clear()
    renderAt('/')

    expect(screen.queryByRole('link')).not.toBeInTheDocument()
  })
})

describe('Notifications page (ATC-085)', () => {
  it('shows what happened, the newest first', async () => {
    renderAt('/notifications')

    const rows = await screen.findAllByRole('listitem')
    expect(rows).toHaveLength(2)
    expect(rows[0]).toHaveTextContent('It is time: Watering')
    expect(rows[0]).toHaveTextContent('Beans · Sat 10 Jan, 6:00 am')
    expect(within(rows[0]).getByText('New')).toBeInTheDocument()
    expect(rows[1]).toHaveTextContent('Your request was not approved')
    expect(rows[1]).toHaveTextContent('Reason: Number not found')
    expect(within(rows[1]).queryByText('New')).not.toBeInTheDocument()
  })

  it('uses the language of the user, also for older ones', async () => {
    usePreferencesStore.setState({ language: 'si' })
    renderAt('/notifications')

    expect(await screen.findByText('දැන් වේලාවයි: ජලය දැමීම')).toBeInTheDocument()
    expect(screen.getByText(/බෝංචි/)).toBeInTheDocument()
  })

  it('opens the related record and marks it as read', async () => {
    const router = renderAt('/notifications')

    await userEvent.click(await screen.findByRole('link', { name: /It is time: Watering/ }))

    expect(router.state.location.pathname + router.state.location.search).toBe(
      '/farm/reminders?reminder=3',
    )
    await waitFor(() => expect(requests).toEqual([`${URL}/8/read`]))
    expect(await screen.findByRole('link', { name: 'Notifications' })).toBeInTheDocument()
  })

  it('does not mark one that was read before again', async () => {
    renderAt('/notifications')

    await userEvent.click(await screen.findByRole('link', { name: /not approved/ }))

    expect(requests).toEqual([])
  })

  it('marks all that the user can see as read', async () => {
    renderAt('/notifications')

    await userEvent.click(await screen.findByRole('button', { name: 'Mark all as read' }))

    await waitFor(() => expect(screen.queryByText('New')).not.toBeInTheDocument())
    expect(requests).toEqual([`${URL}/read-all?upToId=8`])
    expect(screen.queryByRole('button', { name: 'Mark all as read' })).not.toBeInTheDocument()
  })

  it('has older pages', async () => {
    totalPages = 2
    renderAt('/notifications')

    await userEvent.click(await screen.findByRole('button', { name: 'Older' }))

    expect(await screen.findByText('Page 2 of 2')).toBeInTheDocument()
    await waitFor(() => expect(screen.getAllByRole('listitem')).toHaveLength(1))
    // The newest one is on the first page
    expect(screen.queryByRole('button', { name: 'Mark all as read' })).not.toBeInTheDocument()
  })

  it.each([
    ['VERIFICATION_RESULT', { role: 'OFFICER', result: 'APPROVED' }, 'officer account is approved'],
    ['VERIFICATION_RESULT', { role: 'FARMER', result: 'APPROVED' }, 'verified farmer now'],
    ['VERIFICATION_RESULT', { role: 'DEALER', result: 'REMOVED' }, 'approval was removed'],
    ['WEATHER_ALERT', {}, 'Weather alert for your crop'],
    ['OFFER_UPDATE', {}, 'News about an offer'],
    ['OFFER_UPDATE', { result: 'SOMETHING_NEWER' }, 'News about an offer'],
    ['OFFER_UPDATE', { result: 'SUBMITTED' }, 'You have a new offer'],
    ['OFFER_UPDATE', { result: 'UPDATED' }, 'A buyer changed an offer'],
    ['OFFER_UPDATE', { result: 'WITHDRAWN' }, 'A buyer took back an offer'],
    ['OFFER_UPDATE', { result: 'ACCEPTED' }, 'Your offer was accepted'],
    ['OFFER_UPDATE', { result: 'REJECTED' }, 'Your offer was not accepted'],
    ['OFFER_UPDATE', { result: 'ENDS_TODAY_FARMER' }, 'An offer ends today'],
    ['OFFER_UPDATE', { result: 'ENDS_TODAY_BUYER' }, 'Your offer ends today'],
    ['OFFER_UPDATE', { result: 'ENDED' }, 'Your offer has ended'],
    ['MODERATION', {}, 'There is news for you'],
    ['MODERATION', { result: 'REPORT_REVIEWED' }, 'Your report was reviewed'],
    ['MODERATION', { result: 'WARNED', reason: 'Use a real photo' }, 'Use a real photo'],
    ['MODERATION', { result: 'LISTING_HIDDEN' }, 'hid your listing'],
    ['MODERATION', { result: 'LISTING_REMOVED' }, 'removed your listing'],
    ['MODERATION', { result: 'LISTING_SHOWN_AGAIN' }, 'not hidden any more'],
    [
      'MODERATION',
      { result: 'PRODUCT_APPROVED', product: 'Test Spade' },
      'Test Spade · Farmers can',
    ],
    [
      'MODERATION',
      { result: 'PRODUCT_REJECTED', product: 'Test Spade', reason: 'Wrong photo' },
      'Test Spade · Wrong photo',
    ],
    ['ORDER_STATUS', {}, 'An order has a new status'],
    ['ORDER_STATUS', { result: 'SOMETHING_NEWER' }, 'An order has a new status'],
    ['ORDER_STATUS', { result: 'AWAITING_CONFIRMATION' }, 'suggested a collection date'],
    ['ORDER_STATUS', { result: 'READY_FOR_COLLECTION' }, 'confirmed the collection date'],
    ['ORDER_STATUS', { result: 'FINAL_QUANTITY' }, 'entered the final quantity'],
    ['ORDER_STATUS', { result: 'COMPLETED' }, 'The sale is completed'],
    ['ORDER_STATUS', { result: 'CANCELLED' }, 'An order was cancelled'],
    [
      'ORDER_STATUS',
      { result: 'INPUT_ORDER_READY', dealer: 'Test Agro' },
      'Test Agro · You can collect them, or the dealer brings them.',
    ],
    [
      'ORDER_STATUS',
      { result: 'INPUT_ORDER_RECEIVED', product: 'Test Spade' },
      'Test Spade · Open the order to answer the farmer.',
    ],
    ['ORDER_STATUS', { result: 'INPUT_ENQUIRY_RECEIVED' }, 'A farmer has a question'],
    [
      'ORDER_STATUS',
      { result: 'INPUT_ORDER_CANCELLED', dealer: 'Test Agro', reason: 'Test reason' },
      'Test Agro · Test reason',
    ],
    ['ORDER_STATUS', { result: 'INPUT_ENQUIRY_COMPLETED' }, 'A dealer answered your enquiry'],
    ['GUIDANCE_REVIEW', { result: 'PUBLISHED', title: 'Test advice' }, 'Your advice is published'],
    [
      'GUIDANCE_REVIEW',
      { result: 'SENT_BACK', title: 'Test advice', reason: 'Add the source.' },
      'Test advice · Add the source.',
    ],
    ['PRICE_ALERT', {}, 'Price alert'],
    ['SOMETHING_NEWER', {}, 'There is news for you'],
  ])('has a text for %s', async (type, params, text) => {
    items = [{ ...reminder, type, params: params as Record<string, string> }]
    renderAt('/notifications')

    expect(await screen.findByText(new RegExp(text))).toBeInTheDocument()
  })

  it('names the crop of an offer or order in the language of the user', async () => {
    const params = { cropEn: 'Beans', cropSi: 'බෝංචි' }
    items = [
      { ...reminder, type: 'OFFER_UPDATE', params: { ...params, result: 'SUBMITTED' } },
      { ...refusal, type: 'ORDER_STATUS', params: { ...params, result: 'CANCELLED' } },
    ]
    renderAt('/notifications')

    const rows = await screen.findAllByRole('listitem')
    expect(rows[0]).toHaveTextContent('Beans · Look at it, then accept or reject it.')
    expect(rows[1]).toHaveTextContent('Beans · The reason is in the history of the order.')

    act(() => usePreferencesStore.setState({ language: 'si' }))
    expect(rows[0]).toHaveTextContent('බෝංචි')
    expect(rows[1]).toHaveTextContent('බෝංචි')
  })

  it('names the risk, the day, the farm and the crops of a weather alert (ATC-038)', async () => {
    const params = {
      riskEn: 'Risk of heavy rain',
      riskSi: 'තද වැසි අවදානමක්',
      date: '2026-01-12',
      farm: 'Hill Farm',
      cropEn: 'Beans',
      cropSi: 'බෝංචි',
    }
    const link = '/weather?plotId=7&alert=HEAVY_RAIN:2026-01-12'
    const alert = { ...reminder, type: 'WEATHER_ALERT', link }
    items = [
      { ...alert, id: 12, params: { ...params, moreCrops: '2' } },
      { ...alert, id: 11, params: { ...params, moreCrops: '1' } },
      { ...alert, id: 10, params: { ...params, moreCrops: '0' } },
    ]
    renderAt('/notifications')

    const rows = await screen.findAllByRole('listitem')
    expect(rows[0]).toHaveTextContent(/Risk of heavy rain: Mon 12 Jan/)
    expect(rows[0]).toHaveTextContent('Hill Farm · Beans and 2 more crops')
    expect(rows[1]).toHaveTextContent(/Beans and 1 more crop(?!s)/)
    expect(rows[2]).toHaveTextContent('Hill Farm · Beans')
    expect(rows[2]).not.toHaveTextContent('more crop')
    expect(within(rows[0]!).getByRole('link')).toHaveAttribute('href', link)

    act(() => usePreferencesStore.setState({ language: 'si' }))
    expect(rows[0]).toHaveTextContent(/තද වැසි අවදානමක්: Mon 12 Jan/)
    expect(rows[0]).toHaveTextContent('Hill Farm · බෝංචි සහ තවත් බෝග 2ක්')
  })

  it('says which reference price reached the target of a price alert (ATC-052)', async () => {
    const params = {
      cropEn: 'Test beans',
      cropSi: 'පරීක්ෂණ බෝංචි',
      variety: 'Green',
      unitEn: 'Kilogram',
      market: 'Test Market A',
      direction: 'AT_OR_ABOVE',
      target: '350.00',
      price: '380.50',
      reportDate: '2025-10-14',
    }
    items = [
      { ...reminder, type: 'PRICE_ALERT', params, link: '/prices/alerts?alert=17' },
      { ...refusal, type: 'PRICE_ALERT', params: { ...params, direction: 'AT_OR_BELOW' } },
    ]
    renderAt('/notifications')

    const rows = await screen.findAllByRole('listitem')
    expect(rows[0]).toHaveTextContent('Test beans reached your price')
    expect(rows[0]).toHaveTextContent(
      'Rs 380.50 for 1 Kilogram · Green · Test Market A · Tue 14 Oct 2025. ' +
        'You chose Rs 350 or more. A reference price, not an offer.',
    )
    expect(within(rows[0]).getByRole('link')).toHaveAttribute('href', '/prices/alerts?alert=17')
    expect(rows[1]).toHaveTextContent('You chose Rs 350 or less.')

    act(() => usePreferencesStore.setState({ language: 'si' }))
    expect(rows[0]).toHaveTextContent('පරීක්ෂණ බෝංචි ඔබේ මිලට ළඟා විය')
  })

  it('says so when there is nothing yet, or when it could not be loaded', async () => {
    items = []
    unread = 0
    renderAt('/notifications')
    expect(await screen.findByText('No notifications yet')).toBeInTheDocument()
  })

  it('offers to try again after a problem', async () => {
    status = 500
    renderAt('/notifications')
    expect(await screen.findByText('Your notifications could not be loaded')).toBeInTheDocument()

    status = 200
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('It is time: Watering')).toBeInTheDocument()
  })
})

describe('Notifications when a reload fails (ATC-103)', () => {
  it('keeps the list and says that it may be old', async () => {
    renderAt('/notifications')
    expect(await screen.findAllByRole('listitem')).toHaveLength(2)

    status = 503
    comeBack()

    expect(await screen.findByText('This may be out of date')).toBeInTheDocument()
    expect(screen.getAllByRole('listitem')).toHaveLength(2)
  })

  it('has no accessibility mistakes, (ATC-105)', async () => {
    renderAt('/notifications')
    await screen.findByText(/Beans/)
    expect(await accessibilityProblems()).toEqual([])
  })
})
