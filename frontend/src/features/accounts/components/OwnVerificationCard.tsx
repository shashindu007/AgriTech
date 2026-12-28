import type { UseMutationResult } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { VerificationRules } from '../../../components/verification/VerificationRules'
import { Alert, Badge, Button, Card } from '../../../components/ui'
import type { Verification } from '../api/buyerProfile'
import styles from '../pages/AccountPages.module.css'

type OwnVerificationCardProps = {
  role: 'FARMER' | 'BUYER'
  verification?: Verification
  /** An administrator checks the phone number, so nobody can ask without one */
  hasPhone: boolean
  ask: Pick<UseMutationResult<unknown, Error, void>, 'mutate' | 'isPending' | 'isError'>
  /** Opens the form with the details */
  onAddPhone: () => void
}

/** For farmers and buyers: verified or not, why not, how to ask for it, and the rules (ATC-091). */
export function OwnVerificationCard({
  role,
  verification,
  hasPhone,
  ask,
  onAddPhone,
}: Readonly<OwnVerificationCardProps>) {
  const { t } = useTranslation('accounts')
  const status = verification?.status ?? 'NONE'
  const verified = status === 'APPROVED'
  const canAsk = !verified && status !== 'PENDING'

  return (
    <>
      <Card
        title={t('verification.title')}
        className={styles.card}
        action={
          <Badge tone={verified ? 'green' : 'neutral'}>
            {verified ? t('verification.verified') : t('verification.unverified')}
          </Badge>
        }
      >
        <p className={styles.text}>
          {status === 'NONE' ? t(`verification.none.${role}`) : t(`verification.state.${status}`)}
        </p>
        {!verified && verification?.reason && (
          <Alert tone="warning" title={t('verification.reason')}>
            {verification.reason}
          </Alert>
        )}
        {ask.isError && <Alert tone="error">{t('errors.requestFailed')}</Alert>}
        {canAsk && !hasPhone && (
          <>
            <p className={styles.text}>{t('verification.phoneNeeded')}</p>
            <div>
              <Button onClick={onAddPhone}>{t('verification.addPhone')}</Button>
            </div>
          </>
        )}
        {canAsk && hasPhone && (
          <div>
            <Button disabled={ask.isPending} onClick={() => ask.mutate()}>
              {ask.isPending ? t('verification.asking') : t('verification.ask')}
            </Button>
          </div>
        )}
      </Card>
      <VerificationRules roles={[role]} className={styles.card} />
    </>
  )
}
