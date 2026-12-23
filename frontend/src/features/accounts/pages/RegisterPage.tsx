import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { PageHeader } from '../../../components/ui'
import { RegisterForm } from '../components/RegisterForm'
import styles from './AccountPages.module.css'

/** Sign-up (ATC-001, ATC-007, ATC-008). Open to everyone: no account is needed to see it. */
export function RegisterPage() {
  const { t } = useTranslation('accounts')
  return (
    <div className={styles.page}>
      <PageHeader title={t('register.title')} subtitle={t('register.intro')} />
      <RegisterForm />
      <p className={styles.switch}>
        {t('register.haveAccount')} <Link to="/sign-in">{t('register.signIn')}</Link>
      </p>
    </div>
  )
}
