// Runs once before every test file (wired in vite.config.ts -> test.setupFiles).
// Adds matchers like expect(element).toBeInTheDocument() from jest-dom.
import '@testing-library/jest-dom/vitest'
