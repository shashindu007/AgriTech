import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Alert, Button, Card, PageHeader } from '../../../components/ui'
import { hasAnyRole, hasNoRole, useSessionStore } from '../../../stores/session'
import { useSignOut } from '../api/session'
import { BuyerProfileCard } from '../components/BuyerProfileCard'
import { FarmerProfileCard } from '../components/FarmerProfileCard'
import { PrivacyCard } from '../components/PrivacyCard'
import styles from './AccountPages.module.css'

/**
 * The user's own account, the way to sign out (ATC-002), the profile of a farmer (ATC-004) or a
 * buyer (ATC-007), and what others may see (ATC-006).
 */
export function ProfilePage() {
  const { t } = useTranslation('accounts')
  const user = useSessionStore((state) => state.user)
  const signOut = useSignOut()

  return (
    <div className={styles.page}>
      <PageHeader title={t('profile.title')} />
      <Card title={t('profile.signedInAs')}>
        <dl className={styles.details}>
          <dt>{t('profile.name')}</dt>
          <dd>{user?.fullName}</dd>
          <dt>{t('profile.email')}</dt>
          <dd>{user?.email}</dd>
        </dl>
        {signOut.isError && <Alert tone="error">{t('errors.signOutFailed')}</Alert>}
        <Button variant="secondary" disabled={signOut.isPending} onClick={() => signOut.mutate()}>
          {signOut.isPending ? t('profile.signingOut') : t('profile.signOut')}
        </Button>
      </Card>
      {(hasNoRole(user) || hasAnyRole(user, ['DEALER', 'OFFICER'])) && (
        <p className={styles.switch}>
          <Link to="/application">{t('application.title')}</Link>
        </p>
      )}
      {hasAnyRole(user, ['FARMER']) && <FarmerProfileCard accountName={user?.fullName ?? ''} />}
      {hasAnyRole(user, ['BUYER']) && <BuyerProfileCard accountName={user?.fullName ?? ''} />}
      <PrivacyCard />
      <p className={styles.switch}>
        <Link to="/notifications/settings">{t('profile.notifications')}</Link>
      </p>
    </div>
  )
}
