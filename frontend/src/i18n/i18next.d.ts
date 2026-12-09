// Types the translation keys from the English files, so t('typo.key') is a TypeScript error.
import 'i18next'
import type enCommon from './locales/en/common.json'
import type enMarketplace from './locales/en/marketplace.json'
import type enPrices from './locales/en/prices.json'

declare module 'i18next' {
  interface CustomTypeOptions {
    defaultNS: 'common'
    resources: {
      common: typeof enCommon
      marketplace: typeof enMarketplace
      prices: typeof enPrices
    }
  }
}
