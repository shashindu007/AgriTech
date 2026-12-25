// Which languages the website has (docs/rules/frontend.md, "Languages").
// Kept apart from the i18next setup so the preferences store can use it without a circular import.

/** Every language with translation files. Tamil keys exist, but Tamil text is not ready yet. */
export const ALL_LANGUAGES = ['si', 'en', 'ta'] as const

/** Languages people can choose in the language switch (Release 1: Sinhala and English). */
export const SUPPORTED_LANGUAGES = ['si', 'en'] as const

export type Language = (typeof SUPPORTED_LANGUAGES)[number]

/** Shown on the first visit, before someone chooses. Most users are Sinhala-speaking farmers. */
export const DEFAULT_LANGUAGE: Language = 'si'

export function isSupportedLanguage(value: unknown): value is Language {
  return SUPPORTED_LANGUAGES.includes(value as Language)
}

/** A language code of the server (users.preferred_language): SI, EN or TA */
export type ServerLanguage = 'SI' | 'EN' | 'TA'

/**
 * The website language for the one saved on the account (ATC-005). Tamil text is not ready, so a
 * Tamil user sees English, with a label (TamilFallbackNote). Unknown codes change nothing.
 */
export function fromServerLanguage(code: string | null | undefined): Language | undefined {
  if (code === 'SI') return 'si'
  if (code === 'EN' || code === 'TA') return 'en'
  return undefined
}

export function toServerLanguage(language: Language): ServerLanguage {
  return language === 'si' ? 'SI' : 'EN'
}
