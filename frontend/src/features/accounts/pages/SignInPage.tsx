import { useTranslation } from 'react-i18next'
import { useSearchParams } from 'react-router'
import { Alert, PageHeader } from '../../../components/ui'
import styles from './AccountPages.module.css'

/**
 * Where a new farmer lands after sign-up (ATC-001). The sign-in form itself comes with
 * ATC-002; until then the page only confirms that the account was made.
 */
export function SignInPage() {
  const { t } = useTranslation('accounts')
  const [params] = useSearchParams()
  return (
    <div className={styles.page}>
      <PageHeader title={t('signIn.title')} />
      {params.get('registered') === '1' && (
        <Alert tone="success" title={t('signIn.registeredTitle')}>
          {t('signIn.registeredText')}
        </Alert>
      )}
      <p>{t('signIn.comingSoon')}</p>
    </div>
  )
}
