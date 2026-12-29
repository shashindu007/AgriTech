import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore } from '../../../stores/session'
import type { Privacy } from '../api/privacy'
import { accessibilityProblems } from '../../../test/axe'
import { PrivacyCard } from '../components/PrivacyCard'

const URL = '/api/accounts/me/privacy'

// Made-up people only (docs/rules/README.md)
const NOTHING: Privacy = {
  shareName: false,
  sharePhone: false,
  shareEmail: false,
  shareVillage: false,
  preview: {},
}

let privacy: Privacy
let saveAnswer: (body: Record<string, boolean>) => Response
let saved: unknown[]

const json = (status: number, body: unknown) => Response.json(body, { status })

beforeEach(() => {
  privacy = NOTHING
  saved = []
  saveAnswer = (body) =>
    json(200, {
      ...body,
      preview: {
        name: body.shareName ? 'Test Farmer' : undefined,
        phone: body.sharePhone ? '+94771234567' : undefined,
      },
    })
  signIn('FARMER')
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    if (path !== URL) return json(404, { status: 404 })
    if ((init?.method ?? 'GET') === 'GET') return json(200, privacy)
    const body = JSON.parse(String(init?.body)) as Record<string, boolean>
    saved.push(body)
    return saveAnswer(body)
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function signIn(role: string) {
  useSessionStore
    .getState()
    .signIn('token-1', { id: 1, fullName: 'Test Farmer', email: 'f@example.com', roles: [role] })
}

function renderCard() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <PrivacyCard />
    </QueryClientProvider>,
  )
}

/** The preview line of this detail */
const shown = (detail: string) =>
  within(screen.getByText(detail, { selector: 'dt' }).parentElement as HTMLElement)

describe('Privacy controls (ATC-006)', () => {
  it('hides everything until the user chooses it', async () => {
    renderCard()

    for (const choice of ['My name', 'My phone number', 'My email address', 'My village']) {
      expect(await screen.findByRole('checkbox', { name: choice })).not.toBeChecked()
    }
    expect(shown('Name').getByText('Hidden')).toBeVisible()
    expect(shown('Phone number').getByText('Hidden')).toBeVisible()
  })

  it('saves the choices and shows what others see now', async () => {
    renderCard()

    await userEvent.click(await screen.findByRole('checkbox', { name: 'My name' }))
    await userEvent.click(screen.getByRole('checkbox', { name: 'My phone number' }))
    await userEvent.click(screen.getByRole('button', { name: 'Save my choices' }))

    expect(await screen.findByText('Your choices are saved.')).toBeVisible()
    expect(saved).toEqual([
      { shareName: true, sharePhone: true, shareEmail: false, shareVillage: false },
    ])
    expect(shown('Name').getByText('Test Farmer')).toBeVisible()
    expect(shown('Phone number').getByText('+94771234567')).toBeVisible()
    expect(shown('Email address').getByText('Hidden')).toBeVisible()
  })

  it('shows the saved choices', async () => {
    privacy = { ...NOTHING, shareEmail: true, preview: { email: 'f@example.com' } }
    renderCard()

    expect(await screen.findByRole('checkbox', { name: 'My email address' })).toBeChecked()
    expect(shown('Email address').getByText('f@example.com')).toBeVisible()
  })

  it('offers the village to farmers only', async () => {
    signIn('BUYER')
    renderCard()

    expect(await screen.findByRole('checkbox', { name: 'My name' })).toBeVisible()
    expect(screen.queryByRole('checkbox', { name: 'My village' })).not.toBeInTheDocument()
    expect(screen.queryByText('Village', { selector: 'dt' })).not.toBeInTheDocument()
  })

  it('says so when the choices were not saved', async () => {
    saveAnswer = () => json(500, { status: 500 })
    renderCard()

    await userEvent.click(await screen.findByRole('checkbox', { name: 'My name' }))
    await userEvent.click(screen.getByRole('button', { name: 'Save my choices' }))

    expect(await screen.findByText(/Your choices were not saved/)).toBeVisible()
    expect(shown('Name').getByText('Hidden')).toBeVisible()
  })

  it('loads the choices again after a problem', async () => {
    const answer = globalThis.fetch
    vi.stubGlobal('fetch', async () => json(500, { status: 500 }))
    renderCard()
    const again = await screen.findByRole('button', { name: 'Try again' })
    expect(await accessibilityProblems()).toEqual([])
    vi.stubGlobal('fetch', answer)

    await userEvent.click(again)

    expect(await screen.findByRole('checkbox', { name: 'My name' })).toBeVisible()
    expect(await accessibilityProblems()).toEqual([])
  })
})
