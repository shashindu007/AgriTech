// Crops, varieties, districts and units have a name in each language (ATC-098).
// A missing translation falls back to English, so a row never shows an empty name.

export type TranslatedNames = {
  nameEn?: string | null
  nameSi?: string | null
  nameTa?: string | null
}

/** The name in the screen's language, or the English name when that translation is empty. */
export function nameIn(item: TranslatedNames | null | undefined, language: string): string {
  if (!item) {
    return ''
  }
  const translated = language === 'si' ? item.nameSi : language === 'ta' ? item.nameTa : null
  return translated || item.nameEn || ''
}

/** Sorts rows by their name in the screen's language (the server sorts by English name). */
export function sortByName<T extends TranslatedNames>(items: readonly T[], language: string): T[] {
  return [...items].sort((a, b) => nameIn(a, language).localeCompare(nameIn(b, language), language))
}
