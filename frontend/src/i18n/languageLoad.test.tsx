import { render, screen, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { LanguageLoadNote } from '../components/layout/LanguageLoadNote'
import { usePreferencesStore } from '../stores/preferences'
import i18n from './index'

const texts = vi.hoisted(() => ({ missing: false }))
vi.mock('./locales/si', async (load) => {
  const { default: words } = await load<typeof import('./locales/si')>()
  return {
    get default() {
      if (texts.missing) throw new TypeError('Failed to fetch dynamically imported module')
      return words
    },
  }
})

const choose = (language: 'en' | 'si') => usePreferencesStore.getState().setLanguage(language)

beforeEach(() => {
  // Not downloaded yet, as on a real visit in English
  Object.keys(i18n.getDataByLanguage('si') ?? {}).forEach((file) =>
    i18n.removeResourceBundle('si', file),
  )
  render(<LanguageLoadNote />)
})

afterEach(() => {
  texts.missing = false
})

it('downloads a language when somebody chooses it', async () => {
  choose('si')

  await waitFor(() => expect(document.documentElement.lang).toBe('si'))
  expect(i18n.t('nav.home')).toBe('මුල් පිටුව')
})

it('keeps the old language and says so when the download fails, and can try again', async () => {
  texts.missing = true
  choose('si')

  expect(await screen.findByText(/^The language could not be downloaded/)).toBeInTheDocument()
  expect(usePreferencesStore.getState().language).toBe('en')
  expect(document.documentElement.lang).toBe('en')

  texts.missing = false
  choose('si')

  await waitFor(() => expect(document.documentElement.lang).toBe('si'))
  expect(screen.queryByText(/could not be downloaded/)).not.toBeInTheDocument()
})
