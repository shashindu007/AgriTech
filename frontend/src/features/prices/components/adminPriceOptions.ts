// Drop-down items for the admin price forms (ATC-051), in the screen's language. The value of
// each item is what the server expects: the English crop name, the market name, the unit code
// and the source code, as in a price file.
import type { TFunction } from 'i18next'
import type { PriceFormOptions } from '../api/queries'
import type { ErrorKey } from '../schemas/adminPriceSchemas'

export type Option = { value: string; label: string }

export type AdminPriceOptions = {
  sources: Option[]
  /** id is for filters; value (the English name) is what a new price sends */
  crops: (Option & { id: number; varieties: string[] })[]
  markets: (Option & { id: number })[]
  units: Option[]
}

/** Sinhala name when the screen is in Sinhala and the name exists, otherwise English. */
export function localName(language: string, english = '', sinhala?: string | null): string {
  return (language === 'si' && sinhala) || english
}

export function adminPriceOptions(
  lists: PriceFormOptions | undefined,
  language: string,
  t: TFunction<'prices'>,
): AdminPriceOptions {
  const byLabel = (a: Option, b: Option) => a.label.localeCompare(b.label, language)
  return {
    sources: (lists?.sources ?? []).map((source) => ({
      value: source.code ?? '',
      // Known sources have a short label in every language; a new one shows its own name
      label: t(`source.${source.code}`, { defaultValue: source.name ?? source.code ?? '' }),
    })),
    crops: (lists?.crops ?? [])
      .map((crop) => ({
        id: crop.id ?? 0,
        value: crop.nameEn ?? '',
        label: localName(language, crop.nameEn, crop.nameSi),
        varieties: crop.varieties ?? [],
      }))
      .sort(byLabel),
    markets: (lists?.markets ?? []).map((market) => ({
      id: market.id ?? 0,
      value: market.name ?? '',
      label: market.name ?? '',
    })),
    units: (lists?.units ?? []).map((unit) => ({
      value: unit.code ?? '',
      label: localName(language, unit.nameEn, unit.nameSi),
    })),
  }
}

/** The text of a form error. Each message from the form rules is a key in admin.errors. */
export function errorText(t: TFunction<'prices'>, message: string | undefined): string | undefined {
  return message ? t(`admin.errors.${message as ErrorKey}`) : undefined
}
