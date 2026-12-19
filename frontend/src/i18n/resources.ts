// All translation files, bundled with the website (small, so no loading step and no flash of
// the wrong language). Add a feature namespace here when a feature adds its own files.
import enCommon from './locales/en/common.json'
import enFarms from './locales/en/farms.json'
import enGuidance from './locales/en/guidance.json'
import enPrices from './locales/en/prices.json'
import siCommon from './locales/si/common.json'
import siFarms from './locales/si/farms.json'
import siGuidance from './locales/si/guidance.json'
import siPrices from './locales/si/prices.json'
import taCommon from './locales/ta/common.json'
import taFarms from './locales/ta/farms.json'
import taGuidance from './locales/ta/guidance.json'
import taPrices from './locales/ta/prices.json'

export const resources = {
  en: { common: enCommon, farms: enFarms, guidance: enGuidance, prices: enPrices },
  si: { common: siCommon, farms: siFarms, guidance: siGuidance, prices: siPrices },
  ta: { common: taCommon, farms: taFarms, guidance: taGuidance, prices: taPrices },
} as const
