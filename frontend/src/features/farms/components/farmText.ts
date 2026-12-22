// Names and messages for the farm screens (ATC-010), in the screen's language.
import type { TFunction } from 'i18next'
import { ApiError } from '../../../api/client'
import type { FarmFormOptions } from '../api/queries'
import type { ErrorKey } from '../schemas/farmSchemas'

/** Sinhala name when the screen is in Sinhala and the name exists, otherwise English. */
function localName(language: string, english = '', sinhala?: string | null): string {
  return (language === 'si' && sinhala) || english
}

export function districtName(
  lists: FarmFormOptions | undefined,
  id: number | undefined,
  language: string,
): string {
  const district = lists?.districts?.find((option) => option.id === id)
  return district ? localName(language, district.nameEn, district.nameSi) : ''
}

export function unitName(
  lists: FarmFormOptions | undefined,
  code: string | undefined,
  language: string,
): string {
  const unit = lists?.areaUnits?.find((option) => option.code === code)
  return unit ? localName(language, unit.nameEn, unit.nameSi) : (code ?? '')
}

/** The text of a form error. Each message from the form rules is a key in errors.*. */
export function errorText(t: TFunction<'farms'>, message: string | undefined): string | undefined {
  return message ? t(`errors.${message as ErrorKey}`) : undefined
}

/** A number as the screen shows it: 4,046.86 (the same in every language). */
export function formatNumber(value: number | undefined): string {
  return (value ?? 0).toLocaleString('en-LK', { maximumFractionDigits: 3 })
}

/**
 * What a failed save means for the form.
 * - fields: the server did not accept these fields (400); they are marked on the form
 * - nameTaken: the name is already used (409); marked on the name field
 * - message: anything else, shown once above the buttons
 */
export type SaveProblem =
  | { kind: 'fields'; fields: string[] }
  | { kind: 'nameTaken' }
  | { kind: 'message'; key: 'notFound' | 'saveFailed' }

export function saveProblem(error: unknown): SaveProblem {
  if (error instanceof ApiError) {
    if (error.code === 'VALIDATION_FAILED') {
      const body = error.body as { errors?: { field?: string }[] } | null
      const fields = (body?.errors ?? []).flatMap((invalid) =>
        invalid.field ? [invalid.field] : [],
      )
      return { kind: 'fields', fields }
    }
    if (error.status === 409) {
      return { kind: 'nameTaken' }
    }
    if (error.status === 404) {
      return { kind: 'message', key: 'notFound' }
    }
  }
  return { kind: 'message', key: 'saveFailed' }
}

/** One message for a failure that has no form field, for example removing a plot. */
export function messageKey(error: unknown): 'notFound' | 'saveFailed' {
  const found = saveProblem(error)
  return found.kind === 'message' ? found.key : 'saveFailed'
}
