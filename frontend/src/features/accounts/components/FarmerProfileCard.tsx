import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert, Button, Card } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import { useFarmerProfile, useRequestFarmerVerification } from '../api/farmerProfile'
import { useRegisterFormOptions } from '../api/registration'
import styles from '../pages/AccountPages.module.css'
import { FarmerProfileForm } from './FarmerProfileForm'
import { OwnVerificationCard } from './OwnVerificationCard'

/** The farmer's own details, to look at and change (ATC-004), and the verification (ATC-091). */
export function FarmerProfileCard({ accountName }: Readonly<{ accountName: string }>) {
  const { t, i18n } = useTranslation('accounts')
  const farmer = useFarmerProfile()
  const ask = useRequestFarmerVerification()
  const lists = useRegisterFormOptions()
  const [editing, setEditing] = useState(false)

  if (farmer.isPending) {
    return <p role="status">{t('farmer.loading')}</p>
  }
  if (farmer.data === undefined) {
    return (
      <Card title={t('farmer.title')} className={styles.card}>
        <Alert tone="error">{t('errors.profileNotLoaded')}</Alert>
        <div>
          <Button variant="secondary" onClick={() => void farmer.refetch()}>
            {t('buyer.tryAgain')}
          </Button>
        </div>
      </Card>
    )
  }

  const saved = farmer.data
  if (editing || saved === null) {
    return (
      <Card title={t('farmer.title')} className={styles.card}>
        <FarmerProfileForm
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
  const notGiven = t('buyer.notGiven')
  return (
    <>
      <Card title={t('farmer.title')}>
        <dl className={styles.details}>
          <dt>{t('register.district')}</dt>
          <dd>{nameIn(district, i18n.language) || '…'}</dd>
          <dt>{t('farmer.village')}</dt>
          <dd>{details?.village ?? notGiven}</dd>
          <dt>{t('farmer.phone')}</dt>
          <dd>{details?.phone ?? notGiven}</dd>
          <dt>{t('farmer.farmingSince')}</dt>
          <dd>{details?.farmingSince ?? notGiven}</dd>
          <dt>{t('farmer.about')}</dt>
          <dd>{details?.about ?? notGiven}</dd>
        </dl>
        <p className={styles.text}>{t('farmer.privateHint')}</p>
        <Button variant="secondary" onClick={() => setEditing(true)}>
          {t('buyer.edit')}
        </Button>
      </Card>
      <OwnVerificationCard
        role="FARMER"
        verification={saved.verification}
        hasPhone={Boolean(details?.phone)}
        ask={ask}
        onAddPhone={() => setEditing(true)}
      />
    </>
  )
}
