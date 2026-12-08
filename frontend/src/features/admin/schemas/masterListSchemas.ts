// Form rules for the master lists (ATC-098). The same limits as the server's request records
// (SaveCropRequest, SaveVarietyRequest, UpdateListNamesRequest), with messages in the user's language.
import type { TFunction } from 'i18next'
import { z } from 'zod'
import { CROP_CATEGORIES } from '../api/queries'

type T = TFunction<'admin'>

/** Crop and variety names: up to 100 characters. District and unit names: up to 50. */
const CROP_NAME_MAX = 100
const LIST_NAME_MAX = 50

function requiredName(t: T, message: string, max: number) {
  return z.string().trim().min(1, message).max(max, t('form.errors.tooLong', { max }))
}

/** An empty optional name is sent as "not given", so the server stores nothing. */
function optionalName(t: T, max: number) {
  return z
    .string()
    .trim()
    .max(max, t('form.errors.tooLong', { max }))
    .transform((value) => value || undefined)
}

export function cropSchema(t: T) {
  return z.object({
    nameEn: requiredName(t, t('form.errors.nameEnRequired'), CROP_NAME_MAX),
    nameSi: requiredName(t, t('form.errors.nameSiRequired'), CROP_NAME_MAX),
    nameTa: optionalName(t, CROP_NAME_MAX),
    category: z
      .string()
      .pipe(z.enum(CROP_CATEGORIES, { error: t('form.errors.categoryRequired') })),
    // The drop-down gives the unit id as text; "" means no default unit
    defaultUnitId: z.string().transform((value) => (value === '' ? undefined : Number(value))),
  })
}

export function varietySchema(t: T) {
  return z.object({
    nameEn: requiredName(t, t('form.errors.nameEnRequired'), CROP_NAME_MAX),
    nameSi: optionalName(t, CROP_NAME_MAX),
    nameTa: optionalName(t, CROP_NAME_MAX),
  })
}

export function listNamesSchema(t: T) {
  return z.object({
    nameEn: requiredName(t, t('form.errors.nameEnRequired'), LIST_NAME_MAX),
    nameSi: requiredName(t, t('form.errors.nameSiRequired'), LIST_NAME_MAX),
    nameTa: optionalName(t, LIST_NAME_MAX),
  })
}

/** What the fields hold while the user types (all text). */
export type NamesFormValues = { nameEn: string; nameSi: string; nameTa: string }
export type CropFormValues = NamesFormValues & { category: string; defaultUnitId: string }
