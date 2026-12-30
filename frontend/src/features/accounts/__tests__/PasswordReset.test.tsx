import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore } from '../../../stores/session'
import { accountsRoutes } from '../routes'

// Made-up people and codes only (docs/rules/README.md)
const CODE = 'test-code-not-a-real-link'

const fetchMock = vi.fn<typeof fetch>()

function answer(status: number, body?: unknown): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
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
  const router = createMemoryRouter(accountsRoutes, { initialEntries: [path] })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return { client, router }
}

const sentBody = (call = 0) => JSON.parse(String(fetchMock.mock.calls[call][1]?.body)) as unknown
const sentPath = (call = 0) => String(fetchMock.mock.calls[call][0])

async function chooseNewPassword(password = 'chilli2027garden', again = password) {
  await userEvent.type(await screen.findByLabelText('New password'), password)
  await userEvent.type(screen.getByLabelText('New password again'), again)
  await userEvent.click(screen.getByRole('button', { name: 'Save the new password' }))
}

describe('Forgotten password (ATC-003)', () => {
  it('leads from sign-in to the request for a link', async () => {
    const { router } = renderAt('/sign-in')

    await userEvent.click(await screen.findByRole('link', { name: 'Forgot your password?' }))

    expect(await screen.findByRole('heading', { name: 'Forgot your password?' })).toBeVisible()
    expect(router.state.location.pathname).toBe('/forgot-password')
  })

  it('asks for a link and says the same whatever the server knows', async () => {
    fetchMock.mockResolvedValueOnce(answer(202))
    renderAt('/forgot-password')

    await userEvent.type(await screen.findByLabelText('Email address'), ' test@example.com ')
    await userEvent.click(screen.getByRole('button', { name: 'Send the link' }))

    expect(await screen.findByText('Check your email')).toBeVisible()
    expect(screen.getByText(/If an account has this email address/)).toBeVisible()
    expect(sentPath()).toBe('/api/accounts/password-reset/request')
    expect(sentBody()).toEqual({ email: 'test@example.com' })
    expect(screen.queryByRole('button', { name: 'Send the link' })).not.toBeInTheDocument()
  })

  it('checks the email before sending and says when the server was not reached', async () => {
    fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'))
    renderAt('/forgot-password')

    await userEvent.click(await screen.findByRole('button', { name: 'Send the link' }))
    expect(await screen.findByText('Enter your email address.')).toBeVisible()
    expect(fetchMock).not.toHaveBeenCalled()

    await userEvent.type(screen.getByLabelText('Email address'), 'test@example.com')
    await userEvent.click(screen.getByRole('button', { name: 'Send the link' }))
    expect(await screen.findByText(/Your request could not be sent/)).toBeVisible()
  })

  it.each([
    ['/forgot-password', 'Send the link'],
    [`/reset-password#token=${CODE}`, 'Save the new password'],
  ])('says to wait after too many requests (ATC-100): %s', async (path, button) => {
    fetchMock.mockResolvedValueOnce(answer(429, { status: 429, code: 'TOO_MANY_REQUESTS' }))
    renderAt(path)

    if (path === '/forgot-password') {
      await userEvent.type(await screen.findByLabelText('Email address'), 'test@example.com')
      await userEvent.click(screen.getByRole('button', { name: button }))
    } else {
      await chooseNewPassword()
    }

    expect(await screen.findByText(/Too many attempts\. Wait a few minutes/)).toBeVisible()
    expect(screen.getByRole('button', { name: button })).toBeEnabled()
  })

  it('takes the code out of the address and saves the new password with it', async () => {
    fetchMock.mockResolvedValueOnce(answer(204))
    const { router } = renderAt(`/reset-password#token=${CODE}`)

    await waitFor(() => expect(router.state.location.hash).toBe(''))
    await chooseNewPassword()

    await waitFor(() => expect(router.state.location.pathname).toBe('/sign-in'))
    expect(sentPath()).toBe('/api/accounts/password-reset/confirm')
    expect(sentBody()).toEqual({ token: CODE, newPassword: 'chilli2027garden' })
    expect(await screen.findByText('Your password is changed')).toBeVisible()
  })

  it('signs out whoever was signed in in this browser', async () => {
    useSessionStore.getState().signIn('token-1', {
      id: 1,
      fullName: 'Test Farmer',
      email: 'test@example.com',
      preferredLanguage: 'EN',
      roles: ['FARMER'],
    })
    fetchMock.mockResolvedValueOnce(answer(204))
    const { client } = renderAt(`/reset-password#token=${CODE}`)
    client.setQueryData(['farms', 'plots'], ['data of the last person'])

    await chooseNewPassword()

    await waitFor(() => expect(useSessionStore.getState().status).toBe('signedOut'))
    expect(client.getQueryData(['farms', 'plots'])).toBeUndefined()
  })

  it('uses the sign-up rules and wants the same password twice', async () => {
    renderAt(`/reset-password#token=${CODE}`)

    await chooseNewPassword('onlyletters', 'onlyletters')
    expect(
      await screen.findByText('Use at least one letter and one number in the password.'),
    ).toBeVisible()

    await userEvent.clear(screen.getByLabelText('New password'))
    await userEvent.clear(screen.getByLabelText('New password again'))
    await chooseNewPassword('chilli2027garden', 'chilli2027gardem')
    expect(
      await screen.findByText(
        'The two passwords are not the same. Enter the same password in both.',
      ),
    ).toBeVisible()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('offers a new link when this one no longer works', async () => {
    fetchMock.mockResolvedValueOnce(
      answer(400, { status: 400, code: 'BAD_REQUEST', detail: 'This link no longer works.' }),
    )
    renderAt(`/reset-password#token=${CODE}`)

    await chooseNewPassword()

    expect(await screen.findByText('This link no longer works')).toBeVisible()
    expect(screen.getByRole('link', { name: 'Ask for a new link' })).toHaveAttribute(
      'href',
      '/forgot-password',
    )
  })

  it('says so at once when the address has no code', async () => {
    renderAt('/reset-password')

    expect(await screen.findByText('This link no longer works')).toBeVisible()
    expect(screen.queryByLabelText('New password')).not.toBeInTheDocument()
  })

  it('keeps the form when the server was not reached', async () => {
    fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'))
    renderAt(`/reset-password#token=${CODE}`)

    await chooseNewPassword()

    expect(await screen.findByText(/Your password was not changed/)).toBeVisible()
    expect(screen.getByLabelText('New password')).toBeVisible()
  })
})
