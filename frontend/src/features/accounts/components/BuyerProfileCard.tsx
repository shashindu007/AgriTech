import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert, Badge, Button, Card } from '../../../components/ui'
import { VerificationRules } from '../../../components/verification/VerificationRules'
import { nameIn } from '../../../lib/names'
import {
  useBuyerProfile,
  useRequestBuyerVerification,
  type Verification,
} from '../api/buyerProfile'
import { useRegisterFormOptions } from '../api/registration'
import styles from '../pages/AccountPages.module.css'
import { BuyerProfileForm } from './BuyerProfileForm'

/** The buyer's own details, to look at and change, and the verification (ATC-007). */
export function BuyerProfileCard({ accountName }: Readonly<{ accountName: string }>) {
  const { t, i18n } = useTranslation('accounts')
  const buyer = useBuyerProfile()
  const lists = useRegisterFormOptions()
  const [editing, setEditing] = useState(false)

  if (buyer.isPending) {
    return <p role="status">{t('buyer.loading')}</p>
  }
  if (buyer.data === undefined) {
    return (
      <Card title={t('buyer.title')} className={styles.card}>
        <Alert tone="error">{t('errors.profileNotLoaded')}</Alert>
        <div>
          <Button variant="secondary" onClick={() => void buyer.refetch()}>
            {t('buyer.tryAgain')}
          </Button>
        </div>
      </Card>
    )
  }

  const saved = buyer.data
  if (editing || saved === null) {
    return (
      <Card title={t('buyer.title')} className={styles.card}>
        <BuyerProfileForm
          accountName={accountName}
          profile={saved}
          onDone={() => setEditing(false)}
          onCancel={saved ? () => setEditing(false) : undefined}
        />
      </Card>
    )
  }

  const details = saved.profile
  const district = lists.data?.districts?.find(({ id }) => id === details?.districtId)
  return (
    <>
      <Card title={t('buyer.title')}>
        <dl className={styles.details}>
          <dt>{t('buyer.businessName')}</dt>
          <dd>{details?.businessName ?? t('buyer.notGiven')}</dd>
          <dt>{t('buyer.district')}</dt>
          <dd>{nameIn(district, i18n.language) || '…'}</dd>
          <dt>{t('buyer.phone')}</dt>
          <dd>{details?.phone ?? t('buyer.notGiven')}</dd>
        </dl>
        <Button variant="secondary" onClick={() => setEditing(true)}>
          {t('buyer.edit')}
        </Button>
      </Card>
      <VerificationCard verification={saved.verification} />
      <VerificationRules roles={['BUYER']} className={styles.card} />
    </>
  )
}

/** Verified or not, why not, and the button to ask for it. */
function VerificationCard({ verification }: Readonly<{ verification?: Verification }>) {
  const { t } = useTranslation('accounts')
  const ask = useRequestBuyerVerification()
  const status = verification?.status ?? 'NONE'
  const verified = status === 'APPROVED'

  return (
    <Card
      title={t('verification.title')}
      className={styles.card}
      action={
        <Badge tone={verified ? 'green' : 'neutral'}>
          {verified ? t('verification.verified') : t('verification.unverified')}
        </Badge>
      }
    >
      <p className={styles.text}>{t(`verification.buyer.${status}`)}</p>
      {!verified && verification?.reason && (
        <Alert tone="warning" title={t('verification.reason')}>
          {verification.reason}
        </Alert>
      )}
      {ask.isError && <Alert tone="error">{t('errors.requestFailed')}</Alert>}
      {!verified && status !== 'PENDING' && (
        <div>
          <Button disabled={ask.isPending} onClick={() => ask.mutate()}>
            {ask.isPending ? t('verification.asking') : t('verification.ask')}
          </Button>
        </div>
      )}
    </Card>
  )
}
