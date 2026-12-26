import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { LanguageSwitcher } from '../../../components/layout/LanguageSwitcher'
import { fromServerLanguage } from '../../../i18n/languages'
import { usePreferencesStore } from '../../../stores/preferences'
import { useSessionStore, type SessionUser } from '../../../stores/session'
import { useLanguageChoice } from '../api/language'
import { TamilFallbackNote } from '../components/TamilFallbackNote'

// Made-up people only (docs/rules/README.md)
const farmer = (id: number, preferredLanguage: string): SessionUser => ({
  id,
  fullName: 'Test Farmer',
  email: 'f@example.com',
  preferredLanguage,
  roles: ['FARMER'],
})

let requests: { path: string; body: unknown }[]
let answer: (body: { language: string }) => Response

beforeEach(() => {
  requests = []
  answer = ({ language }) => Response.json({ ...farmer(1, language) })
  useSessionStore.getState().clear()
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const body = JSON.parse(String(init?.body)) as { language: string }
    requests.push({ path, body })
    return answer(body)
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

/** The switch and the label, as in the header and above each page */
function Header() {
  const choose = useLanguageChoice()
  return (
    <>
      <LanguageSwitcher onChoose={choose} />
      <TamilFallbackNote />
    </>
  )
}

function renderHeader() {
  const client = new QueryClient({ defaultOptions: { mutations: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <Header />
    </QueryClientProvider>,
  )
}

const signIn = (user: SessionUser) => act(() => useSessionStore.getState().signIn('token-1', user))

describe('Language choice (ATC-005)', () => {
  it('maps the codes of the server, with English for Tamil', () => {
    expect(fromServerLanguage('SI')).toBe('si')
    expect(fromServerLanguage('EN')).toBe('en')
    expect(fromServerLanguage('TA')).toBe('en')
    expect(fromServerLanguage('FR')).toBeUndefined()
    expect(fromServerLanguage(undefined)).toBeUndefined()
  })

  it('opens in the language of the account when someone signs in', () => {
    renderHeader()

    signIn(farmer(1, 'SI'))

    expect(usePreferencesStore.getState().language).toBe('si')
    expect(document.documentElement).toHaveAttribute('lang', 'si')
  })

  it('gives the next person on the same phone their own language', () => {
    renderHeader()
    signIn(farmer(1, 'SI'))
    act(() => useSessionStore.getState().clear())

    signIn(farmer(2, 'EN'))

    expect(usePreferencesStore.getState().language).toBe('en')
  })

  it('keeps a choice made after signing in when the token is renewed', () => {
    renderHeader()
    signIn(farmer(1, 'EN'))
    act(() => usePreferencesStore.getState().setLanguage('si'))

    // A refresh gives the same user again
    signIn(farmer(1, 'EN'))

    expect(usePreferencesStore.getState().language).toBe('si')
  })

  it('saves a new choice on the account of a signed-in user', async () => {
    renderHeader()
    signIn(farmer(1, 'EN'))

    await userEvent.click(screen.getByRole('button', { name: 'සිංහල' }))

    await waitFor(() => expect(useSessionStore.getState().user?.preferredLanguage).toBe('SI'))
    expect(requests).toEqual([{ path: '/api/accounts/me/language', body: { language: 'SI' } }])
    expect(usePreferencesStore.getState().language).toBe('si')
  })

  it('saves nothing for the language the account already has, or when signed out', async () => {
    renderHeader()
    await userEvent.click(screen.getByRole('button', { name: 'සිංහල' }))
    signIn(farmer(1, 'SI'))

    await userEvent.click(screen.getByRole('button', { name: 'සිංහල' }))

    expect(requests).toEqual([])
  })

  it('keeps the new language on the page when saving fails', async () => {
    answer = () => Response.json({ status: 500 }, { status: 500 })
    renderHeader()
    signIn(farmer(1, 'EN'))

    await userEvent.click(screen.getByRole('button', { name: 'සිංහල' }))

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(usePreferencesStore.getState().language).toBe('si')
    expect(useSessionStore.getState().user?.preferredLanguage).toBe('EN')
  })

  it('shows English with a label to a Tamil user until they choose another language', async () => {
    renderHeader()
    signIn(farmer(1, 'TA'))

    expect(usePreferencesStore.getState().language).toBe('en')
    expect(screen.getByText(/Tamil is not ready on the website yet/)).toBeVisible()

    await userEvent.click(screen.getByRole('button', { name: 'සිංහල' }))

    expect(screen.queryByText(/Tamil is not ready/)).not.toBeInTheDocument()
    await waitFor(() => expect(requests).toHaveLength(1))
  })
})
