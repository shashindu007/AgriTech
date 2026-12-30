import { useTranslation } from 'react-i18next'
import { Alert } from '../../../components/ui'

/** Farmers read this before they choose or use a product (ATC-081). It is on every product. */
export function SafetyNotice() {
  const { t } = useTranslation('inputshop')
  return (
    <Alert title={t('safety.title')}>
      <p>{t('safety.text')}</p>
    </Alert>
  )
}
