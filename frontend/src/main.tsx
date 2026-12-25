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
// Translations first, so the first screen is already in the chosen language
import './i18n'
import { App } from './app/App'
import { onUserChange } from './api/client'
import { createQueryClient } from './app/queryClient'

const queryClient = createQueryClient()
// Another user signed in in another tab: nothing of the last user may stay on the screen
onUserChange(() => queryClient.clear())

const rootElement = document.getElementById('root')
if (!rootElement) {
  throw new Error('Root element #root not found in index.html')
}

createRoot(rootElement, reactRootErrorOptions(sentryOn)).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <App />
    </QueryClientProvider>
  </StrictMode>,
)
