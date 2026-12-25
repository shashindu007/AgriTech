// Sets up react-i18next once. Imported first in main.tsx (and in the test setup).
// The preferences store is the single source of truth for the language: this file starts in
// the saved language and follows every change, so components only call setLanguage().
import i18n from 'i18next'
import { initReactI18next } from 'react-i18next'
import { usePreferencesStore } from '../stores/preferences'
import { useSessionStore } from '../stores/session'
import { ALL_LANGUAGES, fromServerLanguage, type Language } from './languages'
import { resources } from './resources'

export { DEFAULT_LANGUAGE, SUPPORTED_LANGUAGES, type Language } from './languages'

function applyLanguage(language: Language) {
  void i18n.changeLanguage(language)
  // Screen readers and the Sinhala font (index.css) read the page language from here
  document.documentElement.lang = language
}

const startLanguage = usePreferencesStore.getState().language

void i18n.use(initReactI18next).init({
  resources,
  lng: startLanguage,
  supportedLngs: ALL_LANGUAGES,
  fallbackLng: 'en',
  defaultNS: 'common',
  ns: ['common'],
  // Resources are bundled, so the first paint is already in the right language
  initAsync: false,
  // React already escapes text
  interpolation: { escapeValue: false },
})
document.documentElement.lang = startLanguage

usePreferencesStore.subscribe((state, previous) => {
  if (state.language !== previous.language) {
    applyLanguage(state.language)
  }
})

// The language is saved on the account (ATC-005): when someone signs in, or the website opens and
// finds their session, it switches to theirs. On a shared phone the next person gets their own.
useSessionStore.subscribe((state, previous) => {
  if (state.user && state.user.id !== previous.user?.id) {
    const language = fromServerLanguage(state.user.preferredLanguage)
    if (language) usePreferencesStore.getState().setLanguage(language)
  }
})

export default i18n
