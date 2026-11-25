// All translation files, bundled with the website (small, so no loading step and no flash of
// the wrong language). Add a feature namespace here when a feature adds its own files.
import enCommon from './locales/en/common.json'
import enPrices from './locales/en/prices.json'
import siCommon from './locales/si/common.json'
import siPrices from './locales/si/prices.json'
import taCommon from './locales/ta/common.json'
import taPrices from './locales/ta/prices.json'

export const resources = {
  en: { common: enCommon, prices: enPrices },
  si: { common: siCommon, prices: siPrices },
  ta: { common: taCommon, prices: taPrices },
} as const
