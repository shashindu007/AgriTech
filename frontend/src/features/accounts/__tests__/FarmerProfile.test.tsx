import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore } from '../../../stores/session'
import type { FarmerProfile } from '../api/farmerProfile'
import { ProfilePage } from '../pages/ProfilePage'
import { accessibilityProblems } from '../../../test/axe'

const URL = '/api/accounts/farmer-profile'

// Made-up people only (docs/rules/README.md)
const saved: FarmerProfile = {
  fullName: 'Test Farmer',
  profile: {
    districtId: 4,
    village: 'Test Village',
    phone: '+94771234567',
    farmingSince: 2010,
    about: 'Paddy and vegetables.',
  },
}

let profile: FarmerProfile | null
let requests: { method: string; path: string; body?: unknown }[]
let changeAnswer: (body: unknown) => Response

const json = (status: number, body: unknown) => Response.json(body, { status })

beforeEach(() => {
  profile = saved
  requests = []
  changeAnswer = () => json(500, {})
  signIn('FARMER')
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
    if (!path.startsWith(URL)) return json(404, { status: 404 })
    if (method === 'GET') {
      return profile ? json(200, profile) : json(404, { status: 404, code: 'NOT_FOUND' })
    }
    const body = init?.body ? JSON.parse(String(init.body)) : undefined
    requests.push({ method, path, body })
    return changeAnswer(body)
  })
  // Fri 25 Dec 2026 in Sri Lanka. Only Date is faked, so timers still run.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-25T04:30:00Z'))
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

function signIn(role: string) {
  useSessionStore
    .getState()
    .signIn('token-1', { id: 1, fullName: 'Test Farmer', email: 'f@example.com', roles: [role] })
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

async function openForm() {
  await userEvent.click(await screen.findByRole('button', { name: 'Change details' }))
  await waitFor(() => expect(screen.getByLabelText('District of your farm')).toHaveValue('4'))
}

describe('Farmer profile (ATC-004)', () => {
  it('shows the saved details and says that they are private', async () => {
    renderPage()

    expect(await screen.findByText('Test Village')).toBeVisible()
    expect(await screen.findByText('Kandy')).toBeVisible()
    expect(screen.getByText('+94771234567')).toBeVisible()
    expect(screen.getByText('2010')).toBeVisible()
    expect(screen.getByText('Paddy and vegetables.')).toBeVisible()
    expect(screen.getByText(/Only you see your phone number and village/)).toBeVisible()
  })

  it('is only for farmers', () => {
    signIn('BUYER')
    renderPage()

    expect(screen.queryByText('Loading your farmer details…')).not.toBeInTheDocument()
    expect(screen.queryByText('Farmer details')).not.toBeInTheDocument()
  })

  it('saves changed details and leaves empty fields out', async () => {
    changeAnswer = (body) => json(200, { ...saved, ...(body as object) })
    renderPage()

    await openForm()
    const name = screen.getByLabelText('Your name')
    await userEvent.clear(name)
    await userEvent.type(name, 'New Name')
    await userEvent.selectOptions(screen.getByLabelText('District of your farm'), 'Galle')
    await userEvent.clear(screen.getByLabelText('Village or town (optional)'))
    await userEvent.clear(screen.getByLabelText('Phone number (optional)'))
    await userEvent.type(screen.getByLabelText('Phone number (optional)'), '071 222 3333')
    await userEvent.clear(screen.getByLabelText('About your farm (optional)'))
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('Galle')).toBeVisible()
    expect(requests).toEqual([
      {
        method: 'PUT',
        path: URL,
        body: {
          fullName: 'New Name',
          profile: { districtId: 7, phone: '071 222 3333', farmingSince: 2010 },
        },
      },
    ])
    expect(useSessionStore.getState().user?.fullName).toBe('New Name')
  })

  it('refuses a year in the future and a wrong phone number before sending', async () => {
    renderPage()

    await openForm()
    const year = screen.getByLabelText('Farming since (optional)')
    await userEvent.clear(year)
    await userEvent.type(year, '2027')
    const phone = screen.getByLabelText('Phone number (optional)')
    await userEvent.clear(phone)
    await userEvent.type(phone, '12345')
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('Enter a year from 1940 until 2026.')).toBeVisible()
    expect(screen.getByText('Enter a phone number like 077 123 4567.')).toBeVisible()
    expect(requests).toEqual([])
  })

  it('shows the field the server refused', async () => {
    changeAnswer = () =>
      json(400, {
        status: 400,
        code: 'VALIDATION_FAILED',
        errors: [{ field: 'profile.districtId', message: 'Choose a district from the list.' }],
      })
    renderPage()

    await openForm()
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    expect(
      await screen.findByText('The server did not accept this. Check it and try again.'),
    ).toBeVisible()
    expect(screen.queryByText(/could not be saved/)).not.toBeInTheDocument()
  })

  it('asks to be verified and then waits', async () => {
    changeAnswer = () => json(201, { ...saved, verification: { status: 'PENDING' } })
    renderPage()

    expect(await screen.findByText(/You can sell without it/)).toBeVisible()
    expect(screen.getByText('How we verify')).toBeVisible()
    await userEvent.click(screen.getByRole('button', { name: 'Ask to be verified' }))

    expect(await screen.findByText(/An administrator has not decided yet/)).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Ask to be verified' })).not.toBeInTheDocument()
    expect(requests).toEqual([
      { method: 'POST', path: `${URL}/verification-request`, body: undefined },
    ])
  })

  it('needs a phone number before asking, and opens the form for it', async () => {
    profile = { ...saved, profile: { districtId: 4 } }
    renderPage()

    expect(await screen.findByText(/Add your phone number first/)).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Ask to be verified' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Add phone number' }))

    expect(screen.getByLabelText('Phone number (optional)')).toBeVisible()
  })

  it('shows why the badge was removed, and lets the farmer ask again', async () => {
    profile = { ...saved, verification: { status: 'REMOVED', reason: 'Test reason' } }
    renderPage()

    expect(await screen.findByText('Test reason')).toBeVisible()
    expect(screen.getByRole('button', { name: 'Ask to be verified' })).toBeEnabled()
  })

  it('warns a verified farmer before a checked detail is changed', async () => {
    profile = { ...saved, verification: { status: 'APPROVED' } }
    renderPage()

    expect(await screen.findByText('Verified')).toBeVisible()
    await openForm()

    expect(screen.getByText(/If you change your name or phone number/)).toBeVisible()
  })

  it('says why an approved dealer cannot change the name here', async () => {
    changeAnswer = () => json(409, { status: 409, code: 'CONFLICT' })
    renderPage()

    await openForm()
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText(/approved your dealer or officer account/)).toBeVisible()
  })

  it('opens the form at once when nothing is saved yet', async () => {
    profile = null
    renderPage()

    expect(await screen.findByLabelText('Your name')).toHaveValue('Test Farmer')
    expect(screen.queryByRole('button', { name: 'Cancel' })).not.toBeInTheDocument()
  })
})

describe('Farmer profile without a mouse, and after a problem (ATC-105)', () => {
  it('moves to the form and back, and says that the details are saved', async () => {
    changeAnswer = (body) => json(200, { ...saved, ...(body as object) })
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Change details' }))
    expect(document.activeElement).toContainElement(screen.getByLabelText('District of your farm'))
    await waitFor(() => expect(screen.getByLabelText('District of your farm')).toHaveValue('4'))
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
