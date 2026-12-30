// Must stay the first import: starts Sentry before the rest of the app loads (app/instrument.ts)
import { sentryOn } from './app/instrument'
import { reactRootErrorOptions } from './app/sentry'
import { QueryClientProvider } from '@tanstack/react-query'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
// Fonts from the design: Figtree for English, Noto Sans Sinhala for Sinhala (self-hosted)
import '@fontsource-variable/figtree'
import '@fontsource-variable/noto-sans-sinhala'
import './index.css'
import { startI18n } from './i18n'
import { App } from './app/App'
import { onUserChange, refreshAccessToken } from './api/client'
import { turnOffPushAtSignOut } from './app/pushAtSignOut'
import { createQueryClient } from './app/queryClient'
import { showStartProblem } from './app/startProblem'

const queryClient = createQueryClient()
// Another user signed in in another tab: nothing of the last user may stay on the screen
onUserChange(() => queryClient.clear())
turnOffPushAtSignOut()
// The access token is only in memory, so after a reload the refresh cookie signs in again. Asked at
// once, while the texts are on their way (ATC-104).
void refreshAccessToken()

const rootElement = document.getElementById('root')
if (!rootElement) {
  throw new Error('Root element #root not found in index.html')
}

// Translations first, so the first screen is already in the chosen language
startI18n().then(
  () =>
    createRoot(rootElement, reactRootErrorOptions(sentryOn)).render(
      <StrictMode>
        <QueryClientProvider client={queryClient}>
          <App />
        </QueryClientProvider>
      </StrictMode>,
    ),
  () => showStartProblem(rootElement),
)
