// Choices this browser remembers: the language and the unit for land areas (ATC-013).
// Saved in localStorage, which is fine for these. Never put the access token there.
// i18n/index.ts listens to this store and switches the text and <html lang> when it changes.
import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'
import { DEFAULT_LANGUAGE, isSupportedLanguage, type Language } from '../i18n/languages'

export const PREFERENCES_STORAGE_KEY = 'agritech-preferences'

type PreferencesState = {
  language: Language
  /** The unit every area is shown in, for example 'PERCH'; '' shows each area as it was entered */
  areaUnit: string
  setLanguage: (language: Language) => void
  setAreaUnit: (code: string) => void
}

/** Builds the store. Tests use it to check that a saved choice is read back. */
export function createPreferencesStore() {
  return create<PreferencesState>()(
    persist(
      (set) => ({
        language: DEFAULT_LANGUAGE,
        areaUnit: '',
        setLanguage: (language) => set({ language }),
        setAreaUnit: (areaUnit) => set({ areaUnit }),
      }),
      {
        name: PREFERENCES_STORAGE_KEY,
        storage: createJSONStorage(() => localStorage),
        partialize: (state) => ({ language: state.language, areaUnit: state.areaUnit }),
        // Ignore a saved value that is not a language we offer (old version, edited by hand). An
        // unknown unit does no harm: areas are then shown as entered.
        merge: (saved, current) => {
          const { language, areaUnit } = (saved ?? {}) as Partial<PreferencesState>
          return {
            ...current,
            ...(isSupportedLanguage(language) && { language }),
            ...(typeof areaUnit === 'string' && { areaUnit }),
          }
        },
      },
    ),
  )
}

export const usePreferencesStore = createPreferencesStore()
