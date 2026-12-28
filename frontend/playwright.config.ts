import { defineConfig, devices } from '@playwright/test'

// Browser tests of whole journeys (docs/testing.md, "Browser tests"). They run against the app in
// Docker, started with `npm run e2e:up`, never against staging or production.
export default defineConfig({
  testDir: './e2e',
  // One journey has many steps, and CI computers are slow
  timeout: 180_000,
  expect: { timeout: 15_000 },
  forbidOnly: Boolean(process.env.CI),
  // No retries: a test that fails only sometimes has to be repaired, not hidden
  retries: 0,
  workers: 2,
  fullyParallel: true,
  reporter: process.env.CI ? [['github'], ['list'], ['html', { open: 'never' }]] : 'list',
  use: {
    baseURL: 'http://localhost:3100',
    actionTimeout: 15_000,
    // What the browser did, to look at after a failure
    trace: 'retain-on-failure',
    locale: 'en-LK',
    timezoneId: 'Asia/Colombo',
  },
  projects: [
    {
      name: 'phone',
      use: { ...devices['Pixel 7'], viewport: { width: 360, height: 740 } },
    },
    {
      name: 'desktop',
      use: { ...devices['Desktop Chrome'], viewport: { width: 1440, height: 900 } },
    },
  ],
})
