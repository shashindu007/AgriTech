// Types the translation keys from the English files, so t('typo.key') is a TypeScript error.
import 'i18next'
import type enAccounts from './locales/en/accounts.json'
import type enAdmin from './locales/en/admin.json'
import type enAnnouncements from './locales/en/announcements.json'
import type enCommon from './locales/en/common.json'
import type enCrops from './locales/en/crops.json'
import type enFarms from './locales/en/farms.json'
import type enFinance from './locales/en/finance.json'
import type enGuidance from './locales/en/guidance.json'
import type enMarketplace from './locales/en/marketplace.json'
import type enNotifications from './locales/en/notifications.json'
import type enPrices from './locales/en/prices.json'
import type enReminders from './locales/en/reminders.json'
import type enTimeline from './locales/en/timeline.json'
import type enWeather from './locales/en/weather.json'
import type enWeatherAlerts from './locales/en/weatherAlerts.json'

declare module 'i18next' {
  interface CustomTypeOptions {
    defaultNS: 'common'
    resources: {
      accounts: typeof enAccounts
      announcements: typeof enAnnouncements
      common: typeof enCommon
      crops: typeof enCrops
      farms: typeof enFarms
      finance: typeof enFinance
      guidance: typeof enGuidance
      marketplace: typeof enMarketplace
      notifications: typeof enNotifications
      prices: typeof enPrices
      reminders: typeof enReminders
      timeline: typeof enTimeline
      admin: typeof enAdmin
      weather: typeof enWeather
      weatherAlerts: typeof enWeatherAlerts
    }
  }
}
