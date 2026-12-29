import { sentryVitePlugin } from '@sentry/vite-plugin'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// Sentry source maps (docs/monitoring/sentry.md). Only the Cloudflare Pages build has
// SENTRY_AUTH_TOKEN. There the plugin makes hidden source maps, uploads them to Sentry and keeps
// them out of dist, so the public website never serves our source code. Without the token
// (laptops, CI, tests) the plugin does nothing.
const sentryAuthToken = process.env.SENTRY_AUTH_TOKEN

// https://vite.dev/config/
export default defineConfig({
  plugins: [
    react(),
    // Keep last, so it sees the final files
    sentryVitePlugin({
      disable: !sentryAuthToken,
      authToken: sentryAuthToken,
      org: process.env.SENTRY_ORG,
      project: process.env.SENTRY_PROJECT ?? 'agritech-web',
      // The git commit Cloudflare is building. Errors then show which version they came from.
      release: { name: process.env.CF_PAGES_COMMIT_SHA, setCommits: false },
      telemetry: false,
    }),
  ],
  // npm run dev: send /api to the backend on this computer (docs/rules/api.md).
  // In Docker, nginx does this; in production, the Cloudflare Pages Function does.
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    globals: true,
    // Longer than findBy may wait (src/test/setup.ts)
    testTimeout: 15_000,
    css: true,
    include: ['src/**/*.test.{ts,tsx}'],
    coverage: {
      provider: 'v8',
      // lcov is read by SonarQube (sonar-project.properties)
      reporter: ['text', 'lcov'],
      include: ['src/**/*.{ts,tsx}'],
      exclude: ['src/**/*.test.{ts,tsx}', 'src/test/**', 'src/api/generated/**', 'src/main.tsx'],
    },
  },
})
