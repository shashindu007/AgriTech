import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore } from '../../../stores/session'
import type { BuyerProfile } from '../api/buyerProfile'
import { ProfilePage } from '../pages/ProfilePage'
import { accessibilityProblems } from '../../../test/axe'

const URL = '/api/accounts/buyer-profile'

// Made-up people only (docs/rules/README.md)
const saved: BuyerProfile = {
  fullName: 'Test Buyer',
  profile: { businessName: 'Test Traders', districtId: 4, phone: '+94771234567' },
  verification: { status: 'NONE' },
}

let profile: BuyerProfile | null
let requests: { method: string; path: string; body?: unknown }[]
let changeAnswer: (body: unknown) => Response

const json = (status: number, body: unknown) => Response.json(body, { status })

beforeEach(() => {
  profile = saved
  requests = []
  changeAnswer = () => json(500, {})
  signIn('BUYER')
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    if (path === '/api/accounts/register/form-options') {
      return json(200, {
        districts: [
          { id: 4, nameEn: 'Kandy', nameSi: 'මහනුවර' },
          { id: 7, nameEn: 'Galle', nameSi: 'ගාල්ල' },
        ],
      })
    }
    if (method === 'GET') {
      return profile ? json(200, profile) : json(404, { status: 404, code: 'NOT_FOUND' })
    }
    const body = init?.body ? JSON.parse(String(init.body)) : undefined
    requests.push({ method, path, body })
    return changeAnswer(body)
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function signIn(role: string) {
  useSessionStore
    .getState()
    .signIn('token-1', { id: 1, fullName: 'Test Buyer', email: 'b@example.com', roles: [role] })
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ProfilePage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('Buyer profile (ATC-007)', () => {
  it('shows the details and that the buyer is not verified', async () => {
    renderPage()

    expect(await screen.findByText('Test Traders')).toBeInTheDocument()
    expect(await screen.findByText('Kandy')).toBeInTheDocument()
    expect(screen.getByText('Unverified')).toBeInTheDocument()
  })

  it('is only for buyers', () => {
    signIn('FARMER')
    renderPage()

    expect(screen.queryByText('Loading your details…')).not.toBeInTheDocument()
    expect(screen.queryByText('Buyer details')).not.toBeInTheDocument()
  })

  it('saves changed details', async () => {
    changeAnswer = (body) => json(200, { ...saved, ...(body as object) })
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Change details' }))
    await waitFor(() => expect(screen.getByLabelText('Your district')).toHaveValue('4'))
    const name = screen.getByLabelText('Your name')
    await userEvent.clear(name)
    await userEvent.type(name, 'New Name')
    await userEvent.clear(screen.getByLabelText('Business name (optional)'))
    await userEvent.selectOptions(screen.getByLabelText('Your district'), 'Galle')
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('Galle')).toBeInTheDocument()
    expect(requests).toEqual([
      {
        method: 'PUT',
        path: URL,
        body: { fullName: 'New Name', profile: { districtId: 7, phone: '+94771234567' } },
      },
    ])
    // Also in the card about the account
    expect(screen.getByText('New Name')).toBeInTheDocument()
    expect(screen.getByText('Not given')).toBeInTheDocument()
  })

  it('checks the phone number before sending, and marks what the server refuses', async () => {
    changeAnswer = () =>
      json(400, { code: 'VALIDATION_FAILED', errors: [{ field: 'profile.districtId' }] })
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Change details' }))
    await waitFor(() => expect(screen.getByLabelText('Your district')).toHaveValue('4'))
    const phone = screen.getByLabelText('Phone number (optional)')

    await userEvent.clear(phone)
    await userEvent.type(phone, '12345')
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))
    expect(await screen.findByText('Enter a phone number like 077 123 4567.')).toBeInTheDocument()
    expect(requests).toEqual([])

    await userEvent.clear(phone)
    await userEvent.type(phone, '077 123-4567')
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))
    expect(
      await screen.findByText('The server did not accept this. Check it and try again.'),
    ).toBeInTheDocument()
  })

  it('asks for the details when nothing is saved yet', async () => {
    profile = null
    renderPage()

    expect(await screen.findByLabelText('Your name')).toHaveValue('Test Buyer')
    expect(screen.queryByRole('button', { name: 'Cancel' })).not.toBeInTheDocument()
  })

  it('asks to be verified and then waits', async () => {
    changeAnswer = () => json(201, { ...saved, verification: { status: 'PENDING' } })
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Ask to be verified' }))

    expect(
      await screen.findByText('You asked to be verified. An administrator has not decided yet.'),
    ).toBeInTheDocument()
    expect(screen.getByText('Unverified')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Ask to be verified' })).not.toBeInTheDocument()
    expect(requests).toEqual([
      { method: 'POST', path: `${URL}/verification-request`, body: undefined },
    ])
  })

  it('needs a phone number before asking, and opens the form for it', async () => {
    profile = { ...saved, profile: { districtId: 4 } }
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Add phone number' }))

    expect(screen.getByLabelText('Phone number (optional)')).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it('shows why it was refused, and lets the buyer ask again', async () => {
    profile = { ...saved, verification: { status: 'REJECTED', reason: 'Name not found' } }
    renderPage()

    expect(await screen.findByText('Name not found')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Ask to be verified' })).toBeEnabled()
  })

  it('warns a verified buyer before the name is changed', async () => {
    profile = { ...saved, verification: { status: 'APPROVED' } }
    renderPage()

    expect(await screen.findByText('Verified')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Change details' }))

    expect(
      screen.getByText(
        'If you change your name, business name or phone number, you have to ask to be verified again.',
      ),
    ).toBeInTheDocument()
  })
})

describe('Buyer profile without a mouse, and after a problem (ATC-105)', () => {
  it('moves to the form and back, and says that the details are saved', async () => {
    changeAnswer = (body) => json(200, { ...saved, ...(body as object) })
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Change details' }))
    expect(document.activeElement).toContainElement(screen.getByLabelText('Your district'))
    await waitFor(() => expect(screen.getByLabelText('Your district')).toHaveValue('4'))
    expect(await accessibilityProblems()).toEqual([])
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('Your details are saved.')).toBeVisible()
    expect(document.activeElement).toContainElement(
      screen.getByRole('button', { name: 'Change details' }),
    )

    await userEvent.click(screen.getByRole('button', { name: 'Change details' }))
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(screen.queryByText('Your details are saved.')).not.toBeInTheDocument()
  })

  it('loads the details again after a problem', async () => {
    const answer = globalThis.fetch
    vi.stubGlobal('fetch', async (path: string, init?: RequestInit) =>
      path === URL ? json(500, { status: 500 }) : answer(path, init),
    )
    renderPage()
    const card = (await screen.findByText(/details could not be loaded/i)).closest(
      'section',
    ) as HTMLElement
    vi.stubGlobal('fetch', answer)

    await userEvent.click(within(card).getByRole('button', { name: 'Try again' }))

    expect(await screen.findByRole('button', { name: 'Change details' })).toBeVisible()
  })
})
