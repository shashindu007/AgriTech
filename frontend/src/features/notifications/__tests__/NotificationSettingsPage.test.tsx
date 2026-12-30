import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, render, screen } from '@testing-library/react'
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
let pushKey: string | null
let saved: PreferenceChoices[]

beforeEach(() => {
  preferences = {
    items: [
      { type: 'CROP_REMINDER', inApp: true, canSwitchOff: true, email: false, push: true },
      { type: 'WEATHER_ALERT', inApp: false, canSwitchOff: true, email: false, push: false },
      { type: 'PRICE_ALERT', inApp: false, canSwitchOff: true, email: false, push: false },
      { type: 'OFFER_UPDATE', inApp: false, canSwitchOff: true, email: false, push: false },
      { type: 'ORDER_STATUS', inApp: true, canSwitchOff: true, email: true, push: true },
      { type: 'GUIDANCE_REVIEW', inApp: true, canSwitchOff: true, email: true, push: true },
      { type: 'VERIFICATION_RESULT', inApp: true, canSwitchOff: false, email: false, push: true },
      { type: 'MODERATION', inApp: true, canSwitchOff: false, email: false, push: true },
    ],
  }
  status = 200
  saveStatus = 200
  pushKey = null
  saved = []
  signIn('FARMER')
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    if (path.endsWith('/push-key')) return Response.json({ publicKey: pushKey })
    if (path !== URL) return Response.json({ items: [] }, { status: 200 })
    if (init?.method !== 'PUT') return Response.json(preferences, { status })
    const body = JSON.parse(String(init.body)) as PreferenceChoices
    saved.push(body)
    preferences = { items: body.choices as Preferences['items'] }
    return Response.json(preferences, { status: saveStatus })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function signIn(role: 'FARMER' | 'BUYER' | 'OFFICER' | 'ADMIN') {
  useSessionStore.getState().signIn('token-1', {
    id: 1,
    fullName: 'Test Person',
    email: 'test.person@example.com',
    roles: [role],
  })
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

const choice = (name: string) => screen.findByRole('checkbox', { name: `${name} In the app` })
const push = (name: string) => screen.findByRole('checkbox', { name: `${name} On my devices` })
const email = (name: string) => screen.findByRole('checkbox', { name: `${name} By email` })

describe('Notification settings (ATC-086)', () => {
  it('shows the saved choices, and says what each one is', async () => {
    renderPage()

    expect(await choice('Farm work reminders')).toBeChecked()
    expect(await choice('Weather alerts')).not.toBeChecked()
    expect(await choice('Price alerts')).not.toBeChecked()
    expect(await choice('Offers')).not.toBeChecked()
    expect(await choice('Orders')).toHaveAccessibleDescription(/status of an order changes/)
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
          { type: 'CROP_REMINDER', inApp: false, email: false },
          { type: 'WEATHER_ALERT', inApp: false, email: false },
          { type: 'PRICE_ALERT', inApp: false, email: false },
          { type: 'OFFER_UPDATE', inApp: true, email: false },
          { type: 'ORDER_STATUS', inApp: true, email: true },
          { type: 'VERIFICATION_RESULT', inApp: true, email: false },
          { type: 'MODERATION', inApp: true, email: false },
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
    expect(screen.queryByRole('checkbox', { name: /Farm work reminders/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('checkbox', { name: /Weather alerts/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('checkbox', { name: /Price alerts/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('checkbox', { name: /Your advice/ })).not.toBeInTheDocument()
  })

  it('lets an officer switch off news about their advice (ATC-041)', async () => {
    signIn('OFFICER')
    renderPage()

    expect(await choice('Your advice')).toBeChecked()
    expect(await choice('Your advice')).toHaveAccessibleDescription(/publishes your advice/)
    expect(await email('Your advice')).toBeChecked()
    // The two others are the emails about the account
    expect(screen.getAllByRole('checkbox')).toHaveLength(4)

    await userEvent.click(await choice('Your advice'))
    expect(await email('Your advice')).not.toBeChecked()
    await userEvent.click(screen.getByRole('button', { name: 'Save my choices' }))

    expect(await screen.findByText('Your choices are saved.')).toBeVisible()
    expect(saved).toEqual([
      {
        choices: [
          { type: 'GUIDANCE_REVIEW', inApp: false, email: false },
          { type: 'VERIFICATION_RESULT', inApp: true, email: false },
          { type: 'MODERATION', inApp: true, email: false },
        ],
      },
    ])
  })

  it('has only the email choice for news about the account', async () => {
    signIn('ADMIN')
    renderPage()

    expect(await email('Your verification')).not.toBeChecked()
    expect(await email('Messages from an administrator')).toBeEnabled()
    expect(screen.getAllByRole('checkbox')).toHaveLength(2)
    expect(screen.getAllByText('Always in the app')).toHaveLength(2)
  })

  it('sends emails only after the user switched them on, and says where to', async () => {
    renderPage()

    expect(await email('Farm work reminders')).not.toBeChecked()
    expect(await email('Orders')).toBeChecked()
    expect(screen.getByText(/Emails go to test\.person@example\.com/)).toBeVisible()
    expect(screen.getByText(/There is a limit on emails for each day/)).toBeVisible()

    await userEvent.click(await email('Farm work reminders'))
    await userEvent.click(await email('Messages from an administrator'))
    await userEvent.click(screen.getByRole('button', { name: 'Save my choices' }))

    expect(await screen.findByText('Your choices are saved.')).toBeVisible()
    expect(saved[0].choices.filter((one) => one.email).map((one) => one.type)).toEqual([
      'CROP_REMINDER',
      'ORDER_STATUS',
      'MODERATION',
    ])
  })

  it('has no email for news that is off in the app', async () => {
    renderPage()

    expect(await email('Offers')).toBeDisabled()
    await userEvent.click(await choice('Orders'))
    expect(await email('Orders')).toBeDisabled()
    expect(await email('Orders')).not.toBeChecked()

    await userEvent.click(await choice('Offers'))
    await userEvent.click(await email('Offers'))
    await userEvent.click(screen.getByRole('button', { name: 'Save my choices' }))

    expect(await screen.findByText('Your choices are saved.')).toBeVisible()
    expect(saved[0].choices).toContainEqual({ type: 'OFFER_UPDATE', inApp: true, email: true })
    expect(saved[0].choices).toContainEqual({ type: 'ORDER_STATUS', inApp: false, email: false })
  })

  it('has a choice for messages on devices only when the server can send them (ATC-088)', async () => {
    renderPage()
    await choice('Orders')
    expect(screen.queryByRole('checkbox', { name: /On my devices/ })).not.toBeInTheDocument()
    expect(screen.queryByText('Messages on this device')).not.toBeInTheDocument()
    cleanup()

    pushKey = 'test-key'
    renderPage()
    expect(await push('Orders')).toBeChecked()
    expect(await push('Offers')).toBeDisabled()
    expect(screen.getByRole('heading', { name: 'Messages on this device' })).toBeVisible()

    await userEvent.click(await push('Farm work reminders'))
    await userEvent.click(await choice('Orders'))
    expect(await push('Orders')).not.toBeChecked()
    await userEvent.click(screen.getByRole('button', { name: 'Save my choices' }))

    expect(await screen.findByText('Your choices are saved.')).toBeVisible()
    expect(saved[0].choices.filter((one) => one.push).map((one) => one.type)).toEqual([
      'VERIFICATION_RESULT',
      'MODERATION',
    ])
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
