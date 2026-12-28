import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore } from '../../../stores/session'
import { accountsRoutes, ownAccountRoutes } from '../routes'

// Made-up people only (docs/rules/README.md)
const user = {
  id: 1,
  fullName: 'Test Farmer',
  email: 'test@example.com',
  preferredLanguage: 'EN',
  roles: ['FARMER'],
}

const fetchMock = vi.fn<typeof fetch>()

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
  })
}

beforeEach(() => {
  vi.stubGlobal('fetch', fetchMock)
  useSessionStore.getState().clear()
})

afterEach(() => {
  fetchMock.mockReset()
  vi.unstubAllGlobals()
})

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  client.setQueryData(['farms', 'plots'], ['data of the last person'])
  const router = createMemoryRouter(
    [{ path: '/', element: <h1>Home</h1> }, ...accountsRoutes, ...ownAccountRoutes],
    {
      initialEntries: [path],
    },
  )
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return { client, router }
}

async function fillInAndSend() {
  await userEvent.type(await screen.findByLabelText('Email address'), 'test@example.com')
  await userEvent.type(screen.getByLabelText('Password'), 'paddy2026field')
  await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))
}

describe('Sign-in page', () => {
  it('signs in, opens Home and forgets what the last person loaded', async () => {
    fetchMock.mockResolvedValueOnce(json(200, { accessToken: 'token-1', user }))
    const { client, router } = renderAt('/sign-in')

    await fillInAndSend()

    await waitFor(() => expect(router.state.location.pathname).toBe('/'))
    expect(JSON.parse(String(fetchMock.mock.calls[0][1]?.body))).toEqual({
      email: 'test@example.com',
      password: 'paddy2026field',
    })
    expect(useSessionStore.getState()).toMatchObject({ status: 'signedIn', user })
    expect(client.getQueryData(['farms', 'plots'])).toBeUndefined()
  })

  it.each([
    [401, 'The email address or password is wrong. Check both and try again.'],
    [429, 'Too many attempts. Wait a few minutes and try again.'],
    [500, 'You could not be signed in. Check your internet connection and try again.'],
  ])('explains a %s answer', async (status, text) => {
    fetchMock.mockResolvedValueOnce(json(status, { status }))
    renderAt('/sign-in')

    await fillInAndSend()

    expect(await screen.findByRole('alert')).toHaveTextContent(text)
    expect(useSessionStore.getState().status).toBe('signedOut')
  })

  it('tells a suspended user where to find the reason', async () => {
    fetchMock.mockResolvedValueOnce(json(403, { status: 403, code: 'ACCOUNT_SUSPENDED' }))
    renderAt('/sign-in')

    await fillInAndSend()

    expect(await screen.findByRole('alert')).toHaveTextContent('Your account is suspended')
  })

  it('asks for both fields before sending anything', async () => {
    renderAt('/sign-in')

    await userEvent.click(await screen.findByRole('button', { name: 'Sign in' }))

    expect(await screen.findByText('Enter your email address.')).toBeInTheDocument()
    expect(screen.getByText('Enter your password.')).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('sends someone who is already signed in to Home', async () => {
    useSessionStore.getState().signIn('token-1', user)

    const { router } = renderAt('/sign-in')

    await waitFor(() => expect(router.state.location.pathname).toBe('/'))
  })
})

describe('Profile page', () => {
  // The cards of the page load their own data, so only sign-out gets a real answer here
  let signOutAnswer: () => Promise<Response>
  beforeEach(() => {
    useSessionStore.getState().signIn('token-1', user)
    fetchMock.mockImplementation((path) =>
      String(path) === '/api/accounts/auth/sign-out'
        ? signOutAnswer()
        : Promise.resolve(json(404, { status: 404 })),
    )
  })

  const signOutCalls = () =>
    fetchMock.mock.calls.filter(([path]) => String(path) === '/api/accounts/auth/sign-out')

  it('shows the own account and signs out', async () => {
    signOutAnswer = () => Promise.resolve(new Response(null, { status: 204 }))
    const { client } = renderAt('/profile')
    expect(await screen.findByText('Test Farmer')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Sign out' }))

    await waitFor(() => expect(useSessionStore.getState().status).toBe('signedOut'))
    expect(signOutCalls()).toHaveLength(1)
    expect(client.getQueryData(['farms', 'plots'])).toBeUndefined()
  })

  it('says so when signing out does not reach the server', async () => {
    signOutAnswer = () => Promise.reject(new TypeError('Failed to fetch'))
    renderAt('/profile')

    await userEvent.click(await screen.findByRole('button', { name: 'Sign out' }))

    expect(await screen.findByText(/You are still signed in\./)).toBeInTheDocument()
    expect(useSessionStore.getState().status).toBe('signedIn')
  })
})
