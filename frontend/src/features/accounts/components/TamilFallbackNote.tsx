import { useTranslation } from 'react-i18next'
import { Alert } from '../../../components/ui'
import { usePreferencesStore } from '../../../stores/preferences'
import { useSessionStore } from '../../../stores/session'

/**
 * Tamil is saved on the account, but the website has no Tamil text yet (ATC-005). The user sees
 * English, and this label says why, until they choose another language.
 */
export function TamilFallbackNote() {
  const { t } = useTranslation()
  const tamil = useSessionStore((state) => state.user?.preferredLanguage === 'TA')
  const english = usePreferencesStore((state) => state.language === 'en')

  if (!tamil || !english) return null
  return <Alert>{t('language.tamilFallback')}</Alert>
}
