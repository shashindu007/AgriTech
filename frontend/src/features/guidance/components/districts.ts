import type { components } from '../../../api/generated/schema'

export type GuidanceDistrict = components['schemas']['GuidanceDistrict']

/**
 * A district's name in the screen language (ATC-043): Sinhala in Sinhala, Tamil in Tamil once
 * the Tamil name is checked, otherwise English. Never a missing name shown as translated.
 */
export function districtName(district: GuidanceDistrict, language: string): string {
  if (language.startsWith('si') && district.nameSi) {
    return district.nameSi
  }
  if (language.startsWith('ta') && district.nameTa) {
    return district.nameTa
  }
  return district.nameEn ?? ''
}

/** How many district names a tile shows before "+2 more", so a tile stays short. */
export const DISTRICTS_SHOWN = 3
