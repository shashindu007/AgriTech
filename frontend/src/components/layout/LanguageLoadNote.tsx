import { useTranslation } from 'react-i18next'
import { useLanguageLoadStore } from '../../i18n/languageLoad'
import { Alert } from '../ui'

/** Says that the chosen language could not be downloaded, so the old one stays (ATC-104). */
export function LanguageLoadNote() {
  const { t } = useTranslation()
  const failed = useLanguageLoadStore((state) => state.failed)
  return failed && <Alert>{t('language.loadFailed')}</Alert>
}
