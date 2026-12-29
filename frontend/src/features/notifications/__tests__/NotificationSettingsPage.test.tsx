import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore } from '../../../stores/session'
import { accessibilityProblems } from '../../../test/axe'
import { notificationsRoutes } from '..'
import type { PreferenceChoices, Preferences } from '../api/preferences'

const URL = '/api/notifications/preferences'

let preferences: Preferences
let status: number
let saveStatus: number
let saved: PreferenceChoices[]

beforeEach(() => {
  preferences = {
    items: [
      { type: 'CROP_REMINDER', inApp: true, canSwitchOff: true },
      { type: 'WEATHER_ALERT', inApp: false, canSwitchOff: true },
      { type: 'PRICE_ALERT', inApp: false, canSwitchOff: true },
      { type: 'OFFER_UPDATE', inApp: false, canSwitchOff: true },
      { type: 'ORDER_STATUS', inApp: true, canSwitchOff: true },
      { type: 'MODERATION', inApp: true, canSwitchOff: false },
      { type: 'GUIDANCE_REVIEW', inApp: true, canSwitchOff: true },
    ],
  }
  status = 200
  saveStatus = 200
  saved = []
  signIn('FARMER')
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    if (path !== URL) return Response.json({ items: [] }, { status: 200 })
    if (init?.method !== 'PUT') return Response.json(preferences, { status })
    const body = JSON.parse(String(init.body)) as PreferenceChoices
    saved.push(body)
    preferences = { items: body.choices }
    return Response.json(preferences, { status: saveStatus })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function signIn(role: 'FARMER' | 'BUYER' | 'OFFICER' | 'ADMIN') {
  useSessionStore.getState().signIn('token-1', { id: 1, fullName: 'Test Person', roles: [role] })
}

function renderPage() {
  const router = createMemoryRouter(notificationsRoutes, {
    initialEntries: ['/notifications/settings'],
  })
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

const choice = (name: string) => screen.findByRole('checkbox', { name })

describe('Notification settings (ATC-086)', () => {
  it('shows the saved choices, and says what each one is', async () => {
    renderPage()

    expect(await choice('Farm work reminders')).toBeChecked()
    expect(await choice('Weather alerts')).not.toBeChecked()
    expect(await choice('Price alerts')).not.toBeChecked()
    expect(await choice('Offers')).not.toBeChecked()
    expect(await choice('Orders')).toHaveAccessibleDescription(/other person sets a date/)
    expect(await accessibilityProblems()).toEqual([])
  })

  it('saves what the user chose', async () => {
    renderPage()

    await userEvent.click(await choice('Farm work reminders'))
    await userEvent.click(await choice('Offers'))
    await userEvent.click(screen.getByRole('button', { name: 'Save my choices' }))

    expect(await screen.findByText('Your choices are saved.')).toBeVisible()
    expect(saved).toEqual([
      {
        choices: [
          { type: 'CROP_REMINDER', inApp: false },
          { type: 'WEATHER_ALERT', inApp: false },
          { type: 'PRICE_ALERT', inApp: false },
          { type: 'OFFER_UPDATE', inApp: true },
          { type: 'ORDER_STATUS', inApp: true },
        ],
      },
    ])
    expect(await choice('Farm work reminders')).not.toBeChecked()

    // The message is about the saved choices, not about a new one
    await userEvent.click(await choice('Orders'))
    expect(screen.queryByText('Your choices are saved.')).not.toBeInTheDocument()
  })

  it('has no farm work, weather alerts or price alerts for a buyer', async () => {
    signIn('BUYER')
    renderPage()

    expect(await choice('Offers')).toBeVisible()
    expect(screen.queryByRole('checkbox', { name: 'Farm work reminders' })).not.toBeInTheDocument()
    expect(screen.queryByRole('checkbox', { name: 'Weather alerts' })).not.toBeInTheDocument()
    expect(screen.queryByRole('checkbox', { name: 'Price alerts' })).not.toBeInTheDocument()
    expect(screen.queryByRole('checkbox', { name: 'Your advice' })).not.toBeInTheDocument()
  })

  it('lets an officer switch off news about their advice (ATC-041)', async () => {
    signIn('OFFICER')
    renderPage()

    expect(await choice('Your advice')).toBeChecked()
    expect(await choice('Your advice')).toHaveAccessibleDescription(/publishes your advice/)
    expect(screen.getAllByRole('checkbox')).toHaveLength(1)

    await userEvent.click(await choice('Your advice'))
    await userEvent.click(screen.getByRole('button', { name: 'Save my choices' }))

    expect(await screen.findByText('Your choices are saved.')).toBeVisible()
    expect(saved).toEqual([{ choices: [{ type: 'GUIDANCE_REVIEW', inApp: false }] }])
  })

  it('shows news about the account without a choice', async () => {
    signIn('ADMIN')
    renderPage()

    expect(await screen.findByText('Your verification')).toBeVisible()
    expect(screen.getByText('Messages from an administrator')).toBeVisible()
    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save my choices' })).not.toBeInTheDocument()
  })

  it('says so when the choices were not saved, and keeps them on the screen', async () => {
    saveStatus = 500
    renderPage()

    await userEvent.click(await choice('Orders'))
    await userEvent.click(screen.getByRole('button', { name: 'Save my choices' }))

    expect(await screen.findByText(/Your choices were not saved/)).toBeVisible()
    expect(await choice('Orders')).not.toBeChecked()
  })

  it('offers to try again after a problem', async () => {
    status = 500
    renderPage()
    expect(await screen.findByText('Your settings could not be loaded')).toBeVisible()

    status = 200
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await choice('Orders')).toBeChecked()
  })

  it('goes back to the list, which has a link to the settings', async () => {
    const router = renderPage()

    await userEvent.click(await screen.findByRole('link', { name: 'Back to notifications' }))
    await userEvent.click(await screen.findByRole('link', { name: 'Notification settings' }))

    expect(router.state.location.pathname).toBe('/notifications/settings')
  })
})
