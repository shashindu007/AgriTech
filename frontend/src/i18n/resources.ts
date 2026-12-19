// All translation files, bundled with the website (small, so no loading step and no flash of
// the wrong language). Add a feature namespace here when a feature adds its own files.
import enAdmin from './locales/en/admin.json'
import enCommon from './locales/en/common.json'
import enGuidance from './locales/en/guidance.json'
import enPrices from './locales/en/prices.json'
import siAdmin from './locales/si/admin.json'
import siCommon from './locales/si/common.json'
import siGuidance from './locales/si/guidance.json'
import siPrices from './locales/si/prices.json'
import taAdmin from './locales/ta/admin.json'
import taCommon from './locales/ta/common.json'
import taGuidance from './locales/ta/guidance.json'
import taPrices from './locales/ta/prices.json'

export const resources = {
  en: { common: enCommon, guidance: enGuidance, prices: enPrices, admin: enAdmin },
  si: { common: siCommon, guidance: siGuidance, prices: siPrices, admin: siAdmin },
  ta: { common: taCommon, guidance: taGuidance, prices: taPrices, admin: taAdmin },
} as const
