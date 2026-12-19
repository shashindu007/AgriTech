// Types the translation keys from the English files, so t('typo.key') is a TypeScript error.
import 'i18next'
import type enAccounts from './locales/en/accounts.json'
import type enAdmin from './locales/en/admin.json'
import type enCommon from './locales/en/common.json'
import type enGuidance from './locales/en/guidance.json'
import type enMarketplace from './locales/en/marketplace.json'
import type enPrices from './locales/en/prices.json'

declare module 'i18next' {
  interface CustomTypeOptions {
    defaultNS: 'common'
    resources: {
      accounts: typeof enAccounts
      common: typeof enCommon
      guidance: typeof enGuidance
      marketplace: typeof enMarketplace
      prices: typeof enPrices
      admin: typeof enAdmin
    }
  }
}
