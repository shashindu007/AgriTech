// Choices this browser remembers: for now only the language.
// Saved in localStorage, which is fine for a language. Never put the access token there.
// i18n/index.ts listens to this store and switches the text and <html lang> when it changes.
import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'
import { DEFAULT_LANGUAGE, isSupportedLanguage, type Language } from '../i18n/languages'

export const PREFERENCES_STORAGE_KEY = 'agritech-preferences'

type PreferencesState = {
  language: Language
  setLanguage: (language: Language) => void
}

/** Builds the store. Tests use it to check that a saved choice is read back. */
export function createPreferencesStore() {
  return create<PreferencesState>()(
    persist(
      (set) => ({
        language: DEFAULT_LANGUAGE,
        setLanguage: (language) => set({ language }),
      }),
      {
        name: PREFERENCES_STORAGE_KEY,
        storage: createJSONStorage(() => localStorage),
        partialize: (state) => ({ language: state.language }),
        // Ignore a saved value that is not a language we offer (old version, edited by hand)
        merge: (saved, current) => {
          const language = (saved as Partial<PreferencesState> | undefined)?.language
          return isSupportedLanguage(language) ? { ...current, language } : current
        },
      },
    ),
  )
}

export const usePreferencesStore = createPreferencesStore()
