// Sets up react-i18next once. main.tsx waits for startI18n() before it shows anything.
// The preferences store is the single source of truth for the language: this file starts in
// the saved language and follows every change, so components only call setLanguage().
//
// Only the language on the screen is downloaded (ATC-104). Both have the same keys
// (locales.test.ts), so a text is never missing.
import i18n from 'i18next'
import { initReactI18next } from 'react-i18next'
import { usePreferencesStore } from '../stores/preferences'
import { useSessionStore } from '../stores/session'
import { useLanguageLoadStore } from './languageLoad'
import { fromServerLanguage, type Language } from './languages'

export { DEFAULT_LANGUAGE, SUPPORTED_LANGUAGES, type Language } from './languages'

const TEXTS = {
  en: () => import('./locales/en'),
  si: () => import('./locales/si'),
}

const isLoaded = (language: Language) => i18n.hasResourceBundle(language, 'common')

/** Downloads the texts of a language, once. */
export async function loadLanguage(language: Language) {
  if (isLoaded(language)) return
  const { default: texts } = await TEXTS[language]()
  Object.entries(texts).forEach(([namespace, words]) =>
    i18n.addResourceBundle(language, namespace, words),
  )
}

function show(language: Language) {
  void i18n.changeLanguage(language)
  // Screen readers and the Sinhala font (index.css) read the page language from here
  document.documentElement.lang = language
}

/** Shows the chosen language. When it cannot be downloaded, the old one stays and the user is told. */
async function change(language: Language, before: Language) {
  try {
    await loadLanguage(language)
  } catch {
    // Not when the user already chose again
    if (usePreferencesStore.getState().language === language) {
      usePreferencesStore.getState().setLanguage(before)
      useLanguageLoadStore.setState({ failed: true })
    }
    return
  }
  if (usePreferencesStore.getState().language === language) show(language)
}

function follow(language: Language, before: Language) {
  if (language === before) return
  useLanguageLoadStore.setState({ failed: false })
  // At once when the texts are there, so nothing flashes in the old language
  if (isLoaded(language)) show(language)
  else void change(language, before)
}

/** Downloads the saved language and starts in it. Fails when it cannot be downloaded. */
export async function startI18n() {
  await i18n.use(initReactI18next).init({
    resources: {},
    fallbackLng: false,
    defaultNS: 'common',
    ns: ['common'],
    // React already escapes text
    interpolation: { escapeValue: false },
  })
  const { language } = usePreferencesStore.getState()
  await loadLanguage(language)
  show(language)
  usePreferencesStore.subscribe((state, previous) => follow(state.language, previous.language))
  // The account of the user can have asked for another language in the meantime
  follow(usePreferencesStore.getState().language, language)
}

// The language is saved on the account (ATC-005): when someone signs in, or the website opens and
// finds their session, it switches to theirs. On a shared phone the next person gets their own.
useSessionStore.subscribe((state, previous) => {
  if (state.user && state.user.id !== previous.user?.id) {
    const language = fromServerLanguage(state.user.preferredLanguage)
    if (language) usePreferencesStore.getState().setLanguage(language)
  }
})

export default i18n
