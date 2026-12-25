// Runs once before every test file (wired in vite.config.ts -> test.setupFiles).
// Adds matchers like expect(element).toBeInTheDocument() from jest-dom and
// cleans up the rendered DOM after each test.
import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach, beforeEach } from 'vitest'
// Translations, as in main.tsx
import '../i18n'
import { usePreferencesStore } from '../stores/preferences'

// Every test starts in English with nothing saved, so tests do not leak into each other
beforeEach(() => {
  usePreferencesStore.setState({ language: 'en', areaUnit: '' })
  localStorage.clear()
})

afterEach(() => {
  cleanup()
})
