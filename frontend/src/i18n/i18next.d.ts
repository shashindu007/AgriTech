// Types the translation keys from the English files, so t('typo.key') is a TypeScript error.
import 'i18next'
import type enAccounts from './locales/en/accounts.json'
import type enCommon from './locales/en/common.json'
import type enGuidance from './locales/en/guidance.json'
import type enPrices from './locales/en/prices.json'

declare module 'i18next' {
  interface CustomTypeOptions {
    defaultNS: 'common'
    resources: {
      accounts: typeof enAccounts
      common: typeof enCommon
      guidance: typeof enGuidance
      prices: typeof enPrices
    }
  }
}
