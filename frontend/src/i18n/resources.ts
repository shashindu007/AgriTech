// All translation files, bundled with the website (small, so no loading step and no flash of
// the wrong language). Add a feature namespace here when a feature adds its own files.
import enAccounts from './locales/en/accounts.json'
import enAdmin from './locales/en/admin.json'
import enCommon from './locales/en/common.json'
import enGuidance from './locales/en/guidance.json'
import enMarketplace from './locales/en/marketplace.json'
import enPrices from './locales/en/prices.json'
import siAccounts from './locales/si/accounts.json'
import siAdmin from './locales/si/admin.json'
import siCommon from './locales/si/common.json'
import siGuidance from './locales/si/guidance.json'
import siMarketplace from './locales/si/marketplace.json'
import siPrices from './locales/si/prices.json'
import taAccounts from './locales/ta/accounts.json'
import taAdmin from './locales/ta/admin.json'
import taCommon from './locales/ta/common.json'
import taGuidance from './locales/ta/guidance.json'
import taMarketplace from './locales/ta/marketplace.json'
import taPrices from './locales/ta/prices.json'

export const resources = {
  en: {
    accounts: enAccounts,
    common: enCommon,
    guidance: enGuidance,
    marketplace: enMarketplace,
    prices: enPrices,
    admin: enAdmin,
  },
  si: {
    accounts: siAccounts,
    common: siCommon,
    guidance: siGuidance,
    marketplace: siMarketplace,
    prices: siPrices,
    admin: siAdmin,
  },
  ta: {
    accounts: taAccounts,
    common: taCommon,
    guidance: taGuidance,
    marketplace: taMarketplace,
    prices: taPrices,
    admin: taAdmin,
  },
} as const
