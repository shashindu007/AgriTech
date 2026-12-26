// All translation files, bundled with the website (small, so no loading step and no flash of
// the wrong language). Add a feature namespace here when a feature adds its own files.
import enAccounts from './locales/en/accounts.json'
import enAdmin from './locales/en/admin.json'
import enAnnouncements from './locales/en/announcements.json'
import enCommon from './locales/en/common.json'
import enCrops from './locales/en/crops.json'
import enFarms from './locales/en/farms.json'
import enFinance from './locales/en/finance.json'
import enGuidance from './locales/en/guidance.json'
import enMarketplace from './locales/en/marketplace.json'
import enNotifications from './locales/en/notifications.json'
import enPrices from './locales/en/prices.json'
import enReminders from './locales/en/reminders.json'
import enTimeline from './locales/en/timeline.json'
import enWeather from './locales/en/weather.json'
import enWeatherAlerts from './locales/en/weatherAlerts.json'
import siAccounts from './locales/si/accounts.json'
import siAdmin from './locales/si/admin.json'
import siAnnouncements from './locales/si/announcements.json'
import siCommon from './locales/si/common.json'
import siCrops from './locales/si/crops.json'
import siFarms from './locales/si/farms.json'
import siFinance from './locales/si/finance.json'
import siGuidance from './locales/si/guidance.json'
import siMarketplace from './locales/si/marketplace.json'
import siNotifications from './locales/si/notifications.json'
import siPrices from './locales/si/prices.json'
import siReminders from './locales/si/reminders.json'
import siTimeline from './locales/si/timeline.json'
import siWeather from './locales/si/weather.json'
import siWeatherAlerts from './locales/si/weatherAlerts.json'
import taAccounts from './locales/ta/accounts.json'
import taAdmin from './locales/ta/admin.json'
import taAnnouncements from './locales/ta/announcements.json'
import taCommon from './locales/ta/common.json'
import taCrops from './locales/ta/crops.json'
import taFarms from './locales/ta/farms.json'
import taFinance from './locales/ta/finance.json'
import taGuidance from './locales/ta/guidance.json'
import taMarketplace from './locales/ta/marketplace.json'
import taNotifications from './locales/ta/notifications.json'
import taPrices from './locales/ta/prices.json'
import taReminders from './locales/ta/reminders.json'
import taTimeline from './locales/ta/timeline.json'
import taWeather from './locales/ta/weather.json'
import taWeatherAlerts from './locales/ta/weatherAlerts.json'

export const resources = {
  en: {
    accounts: enAccounts,
    announcements: enAnnouncements,
    common: enCommon,
    crops: enCrops,
    farms: enFarms,
    finance: enFinance,
    guidance: enGuidance,
    marketplace: enMarketplace,
    notifications: enNotifications,
    prices: enPrices,
    reminders: enReminders,
    timeline: enTimeline,
    admin: enAdmin,
    weather: enWeather,
    weatherAlerts: enWeatherAlerts,
  },
  si: {
    accounts: siAccounts,
    announcements: siAnnouncements,
    common: siCommon,
    crops: siCrops,
    farms: siFarms,
    finance: siFinance,
    guidance: siGuidance,
    marketplace: siMarketplace,
    notifications: siNotifications,
    prices: siPrices,
    reminders: siReminders,
    timeline: siTimeline,
    admin: siAdmin,
    weather: siWeather,
    weatherAlerts: siWeatherAlerts,
  },
  ta: {
    accounts: taAccounts,
    announcements: taAnnouncements,
    common: taCommon,
    crops: taCrops,
    farms: taFarms,
    finance: taFinance,
    guidance: taGuidance,
    marketplace: taMarketplace,
    notifications: taNotifications,
    prices: taPrices,
    reminders: taReminders,
    timeline: taTimeline,
    admin: taAdmin,
    weather: taWeather,
    weatherAlerts: taWeatherAlerts,
  },
} as const
