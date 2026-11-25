// Error tracking first, so it also catches errors while the rest of the app loads
import { initSentry, reactRootErrorOptions } from './app/sentry'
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
import { createQueryClient } from './app/queryClient'

const sentryOn = initSentry()
const queryClient = createQueryClient()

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
