// Runs once before every test file (wired in vite.config.ts -> test.setupFiles).
// Adds matchers like expect(element).toBeInTheDocument() from jest-dom and
// cleans up the rendered DOM after each test.
import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach } from 'vitest'

afterEach(() => {
  cleanup()
})
