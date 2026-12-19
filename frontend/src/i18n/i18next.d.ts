// Types the translation keys from the English files, so t('typo.key') is a TypeScript error.
import 'i18next'
import type enCommon from './locales/en/common.json'
import type enFarms from './locales/en/farms.json'
import type enGuidance from './locales/en/guidance.json'
import type enPrices from './locales/en/prices.json'

declare module 'i18next' {
  interface CustomTypeOptions {
    defaultNS: 'common'
    resources: {
      common: typeof enCommon
      farms: typeof enFarms
      guidance: typeof enGuidance
      prices: typeof enPrices
    }
  }
}
