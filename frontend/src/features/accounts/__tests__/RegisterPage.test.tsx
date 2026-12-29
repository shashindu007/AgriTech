import { onlineManager, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import type { RegisterFormOptions } from '../api/registration'
import { accountsRoutes } from '../routes'
import { accessibilityProblems } from '../../../test/axe'

// Made-up people only (docs/rules/README.md)
const formOptions: RegisterFormOptions = {
  districts: [
    { id: 4, nameEn: 'Kandy', nameSi: 'මහනුවර' },
    { id: 7, nameEn: 'Galle', nameSi: 'ගාල්ල' },
  ],
}

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
  })
}

let sent: unknown[]
let sentTo: string[]
let registerAnswer: () => Response
let offline: boolean

beforeEach(() => {
  sent = []
  sentTo = []
  offline = false
  registerAnswer = () =>
    json(201, { id: 1, fullName: 'Test Farmer', email: 'test@example.com', roles: ['FARMER'] })
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    if (offline) throw new TypeError('Failed to fetch')
    if (String(path) === '/api/accounts/register/form-options') {
      return json(200, formOptions)
    }
    sentTo.push(String(path))
    sent.push(JSON.parse(String(init?.body)))
    return registerAnswer()
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  onlineManager.setOnline(true)
})

function renderPage(routes = accountsRoutes) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(routes, { initialEntries: ['/register'] })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

/** The phone loses or gets its internet connection. */
function setOffline(value: boolean) {
  offline = value
  act(() => onlineManager.setOnline(!value))
}

/** Waits until the district list has arrived. */
async function ready() {
  await waitFor(() => expect(screen.getByLabelText('District of your farm')).toBeEnabled())
}

async function fillIn(email = 'Test@Example.com', password = 'paddy2026field') {
  await userEvent.type(screen.getByLabelText('Your name'), 'Test Farmer')
  await userEvent.type(screen.getByLabelText('Email address'), email)
  await userEvent.type(screen.getByLabelText('Password'), password)
  await userEvent.selectOptions(screen.getByLabelText('District of your farm'), 'Kandy')
}

describe('Sign-up page', () => {
  it('creates the account and opens the sign-in page', async () => {
    const router = renderPage()
    await ready()

    await fillIn()
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/sign-in'))
    expect(sent).toEqual([
      {
        fullName: 'Test Farmer',
        email: 'Test@Example.com',
        password: 'paddy2026field',
        districtId: 4,
        preferredLanguage: 'EN',
      },
    ])
    expect(await screen.findByText('Your account is ready')).toBeInTheDocument()
  })

  it('cannot be sent again while the sign-in page is downloaded (ATC-104)', async () => {
    const neverReady = () => new Promise<never>(() => {})
    renderPage(
      accountsRoutes.map((route) =>
        route.path === 'sign-in' ? { path: 'sign-in', lazy: neverReady } : route,
      ),
    )
    await ready()

    await fillIn()
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }))

    await waitFor(() => expect(sent).toHaveLength(1))
    // Long enough for the answer to arrive
    await act(() => new Promise((resolve) => setTimeout(resolve, 50)))
    expect(screen.queryByRole('button', { name: 'Create account' })).not.toBeInTheDocument()
  })

  it('sends the language the farmer is using', async () => {
    usePreferencesStore.setState({ language: 'si' })
    renderPage()
    await waitFor(() => expect(screen.getByLabelText('ඔබේ ගොවිපළේ දිස්ත්‍රික්කය')).toBeEnabled())

    await userEvent.type(screen.getByLabelText('ඔබේ නම'), 'Test Farmer')
    await userEvent.type(screen.getByLabelText('විද්‍යුත් තැපැල් ලිපිනය'), 'test@example.com')
    await userEvent.type(screen.getByLabelText('මුරපදය'), 'paddy2026field')
    await userEvent.selectOptions(screen.getByLabelText('ඔබේ ගොවිපළේ දිස්ත්‍රික්කය'), 'මහනුවර')
    await userEvent.click(screen.getByRole('button', { name: 'ගිණුම සාදන්න' }))

    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0]).toMatchObject({ preferredLanguage: 'SI', districtId: 4 })
  })

  it('asks a buyer for the business and phone number (ATC-007)', async () => {
    const router = renderPage()
    await ready()
    await fillIn()

    await userEvent.click(screen.getByRole('radio', { name: 'Buyer or trader' }))
    // What was typed stays
    expect(screen.getByLabelText('Your name')).toHaveValue('Test Farmer')
    expect(screen.getByLabelText('Your district')).toHaveValue('4')
    await userEvent.type(screen.getByLabelText('Phone number (optional)'), '123')
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }))
    expect(await screen.findByText('Enter a phone number like 077 123 4567.')).toBeInTheDocument()

    await userEvent.clear(screen.getByLabelText('Phone number (optional)'))
    await userEvent.type(screen.getByLabelText('Phone number (optional)'), '077 123 4567')
    await userEvent.type(screen.getByLabelText('Business name (optional)'), 'Test Traders')
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/sign-in'))
    expect(sentTo).toEqual(['/api/accounts/register/buyer'])
    expect(sent).toEqual([
      {
        account: {
          fullName: 'Test Farmer',
          email: 'Test@Example.com',
          password: 'paddy2026field',
          preferredLanguage: 'EN',
        },
        profile: { businessName: 'Test Traders', districtId: 4, phone: '077 123 4567' },
      },
    ])
  })

  it.each([
    [
      'Agro-dealer',
      'dealer',
      { 'Business name': 'Test Agro', 'Business registration number': 'TEST-REG-1' },
      'District of the business',
      { businessName: 'Test Agro', registrationNumber: 'TEST-REG-1', districtId: 4 },
    ],
    [
      'Agricultural officer',
      'officer',
      { 'Officer ID': 'TEST-OFF-1', 'Smaller service area (optional)': 'Test Division' },
      'District you work in',
      { officerNumber: 'TEST-OFF-1', districtId: 4, serviceArea: 'Test Division' },
    ],
  ])('tells an %s that the account needs approval (ATC-008)', async (...args) => {
    const [kind, path, texts, district, profile] = args
    const router = renderPage()
    await ready()
    await fillIn()

    await userEvent.click(screen.getByRole('radio', { name: kind }))
    expect(screen.getByText(/An administrator checks these accounts first/)).toBeInTheDocument()
    expect(screen.getByLabelText(district)).toHaveValue('4')
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }))
    expect(
      await screen.findByText(/^Enter (the name of your business|your officer ID)/),
    ).toBeInTheDocument()

    for (const [label, text] of Object.entries(texts)) {
      await userEvent.type(screen.getByLabelText(label), text)
    }
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/sign-in'))
    expect(sentTo).toEqual([`/api/accounts/register/${path}`])
    expect(sent[0]).toMatchObject({ profile })
    expect(await screen.findByText(/to see when your account is approved/)).toBeInTheDocument()
  })

  it('marks the field that the server names inside a group', async () => {
    registerAnswer = () =>
      json(400, { code: 'VALIDATION_FAILED', errors: [{ field: 'account.password' }] })
    renderPage()
    await ready()
    await fillIn()
    await userEvent.click(screen.getByRole('radio', { name: 'Buyer or trader' }))
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }))

    expect(
      await screen.findByText('The server did not accept this. Check it and try again.'),
    ).toBeInTheDocument()
    expect(screen.getByLabelText('Password')).toHaveAttribute('aria-invalid', 'true')
    // So a keyboard or screen-reader user is at the mistake (ATC-102)
    expect(screen.getByLabelText('Password')).toHaveFocus()
    expect(await accessibilityProblems()).toEqual([])
  })

  it('says how to fix each field before sending anything', async () => {
    renderPage()
    await ready()

    await userEvent.type(screen.getByLabelText('Email address'), 'not-an-email')
    await userEvent.type(screen.getByLabelText('Password'), 'onlyletters')
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }))

    expect(await screen.findByText('Enter your name with at least 2 letters.')).toBeInTheDocument()
    expect(screen.getByText('Enter an email address like name@example.com.')).toBeInTheDocument()
    expect(
      screen.getByText('Use at least one letter and one number in the password.'),
    ).toBeInTheDocument()
    expect(screen.getByText('Choose the district of your farm.')).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it('marks the email when it already has an account', async () => {
    registerAnswer = () => json(409, { status: 409, code: 'CONFLICT', detail: 'Taken' })
    renderPage()
    await ready()

    await fillIn()
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }))

    expect(
      await screen.findByText(
        'An account with this email address already exists. Sign in instead.',
      ),
    ).toBeInTheDocument()
  })

  it('says so when the page is opened without internet, and loads the list when it is back', async () => {
    setOffline(true)
    renderPage()

    expect(
      await screen.findByText(
        'The district list could not be loaded. Check your internet connection and try again.',
      ),
    ).toBeInTheDocument()
    expect(screen.getByLabelText('District of your farm')).toBeDisabled()

    setOffline(false)
    await ready()
    expect(
      screen.queryByText(
        'The district list could not be loaded. Check your internet connection and try again.',
      ),
    ).not.toBeInTheDocument()
  })

  it('says so when "Create account" is tapped without internet, and does not send it later', async () => {
    renderPage()
    await ready()
    await fillIn()
    setOffline(true)

    await userEvent.click(screen.getByRole('button', { name: 'Create account' }))

    expect(
      await screen.findByText(
        'Your account could not be created. Check your internet connection and try again.',
      ),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Create account' })).toBeEnabled()

    setOffline(false)
    await new Promise((resolve) => setTimeout(resolve, 300))
    expect(sent).toEqual([])
  })

  it('shows a message for a 400 answer without field problems', async () => {
    registerAnswer = () => json(400, { status: 400, code: 'BAD_REQUEST', detail: 'Bad request' })
    renderPage()
    await ready()

    await fillIn()
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }))

    expect(
      await screen.findByText(
        'Your account could not be created. Check your internet connection and try again.',
      ),
    ).toBeInTheDocument()
  })

  it('says to wait after too many new accounts from one place (ATC-100)', async () => {
    registerAnswer = () => json(429, { status: 429, code: 'TOO_MANY_REQUESTS' })
    renderPage()
    await ready()

    await fillIn()
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }))

    expect(
      await screen.findByText('Too many attempts. Wait a few minutes and try again.'),
    ).toBeVisible()
  })

  it('can show the password while typing it', async () => {
    renderPage()
    const password = await screen.findByLabelText('Password')
    expect(password).toHaveAttribute('type', 'password')

    await userEvent.click(screen.getByRole('button', { name: 'Show password' }))

    expect(password).toHaveAttribute('type', 'text')
    expect(screen.getByRole('button', { name: 'Hide password' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
  })
})
