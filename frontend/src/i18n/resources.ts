// All translation files, bundled with the website (small, so no loading step and no flash of
// the wrong language). Add a feature namespace here when a feature adds its own files.
import enCommon from './locales/en/common.json'
import siCommon from './locales/si/common.json'
import taCommon from './locales/ta/common.json'

export const resources = {
  en: { common: enCommon },
  si: { common: siCommon },
  ta: { common: taCommon },
} as const
