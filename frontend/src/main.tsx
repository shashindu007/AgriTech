import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
// Fonts from the design: Figtree for English, Noto Sans Sinhala for Sinhala (self-hosted)
import '@fontsource-variable/figtree'
import '@fontsource-variable/noto-sans-sinhala'
import './index.css'
import { App } from './app/App'

const rootElement = document.getElementById('root')
if (!rootElement) {
  throw new Error('Root element #root not found in index.html')
}

createRoot(rootElement).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
