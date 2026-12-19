// All translation files, bundled with the website (small, so no loading step and no flash of
// the wrong language). Add a feature namespace here when a feature adds its own files.
import enAccounts from './locales/en/accounts.json'
import enCommon from './locales/en/common.json'
import enGuidance from './locales/en/guidance.json'
import enPrices from './locales/en/prices.json'
import siAccounts from './locales/si/accounts.json'
import siCommon from './locales/si/common.json'
import siGuidance from './locales/si/guidance.json'
import siPrices from './locales/si/prices.json'
import taAccounts from './locales/ta/accounts.json'
import taCommon from './locales/ta/common.json'
import taGuidance from './locales/ta/guidance.json'
import taPrices from './locales/ta/prices.json'

export const resources = {
  en: { accounts: enAccounts, common: enCommon, guidance: enGuidance, prices: enPrices },
  si: { accounts: siAccounts, common: siCommon, guidance: siGuidance, prices: siPrices },
  ta: { accounts: taAccounts, common: taCommon, guidance: taGuidance, prices: taPrices },
} as const
