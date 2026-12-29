// Runs once before every test file (wired in vite.config.ts -> test.setupFiles).
// Adds matchers like expect(element).toBeInTheDocument() from jest-dom and
// cleans up the rendered DOM after each test.
import '@testing-library/jest-dom/vitest'
import { cleanup, configure } from '@testing-library/react'
import { afterEach, beforeEach } from 'vitest'
import i18n, { loadLanguage, startI18n } from '../i18n'
import tamil from '../i18n/locales/ta'
import { usePreferencesStore } from '../stores/preferences'

// Translations, as in main.tsx. Both languages, so a test can switch without waiting.
await startI18n()
await Promise.all([loadLanguage('en'), loadLanguage('si')])
// Nobody can choose Tamil yet, but some components are ready for it
Object.entries(tamil).forEach(([file, words]) => i18n.addResourceBundle('ta', file, words))

// A page is loaded when a test opens it (lib/lazyPage.ts), and the first one in a file takes a while
configure({ asyncUtilTimeout: 5000 })

// Every test starts in English with nothing saved, so tests do not leak into each other
beforeEach(() => {
  usePreferencesStore.setState({ language: 'en', areaUnit: '' })
  localStorage.clear()
})

afterEach(() => {
  cleanup()
})
