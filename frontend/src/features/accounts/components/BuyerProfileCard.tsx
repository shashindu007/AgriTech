import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { FocusBox } from '../../../components/layout/FocusBox'
import { Alert, Button, Card } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import { useBuyerProfile, useRequestBuyerVerification } from '../api/buyerProfile'
import { useRegisterFormOptions } from '../api/registration'
import styles from '../pages/AccountPages.module.css'
import { BuyerProfileForm } from './BuyerProfileForm'
import { OwnVerificationCard } from './OwnVerificationCard'

/** The buyer's own details, to look at and change, and the verification (ATC-007). */
export function BuyerProfileCard({ accountName }: Readonly<{ accountName: string }>) {
  const { t, i18n } = useTranslation('accounts')
  const buyer = useBuyerProfile()
  const ask = useRequestBuyerVerification()
  const lists = useRegisterFormOptions()
  const [editing, setEditing] = useState(false)
  const [justSaved, setJustSaved] = useState(false)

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
  const formOpen = editing || saved === null
  const edit = () => {
    setJustSaved(false)
    setEditing(true)
  }
  const finish = () => {
    setJustSaved(true)
    setEditing(false)
  }
  const details = saved?.profile
  const district = lists.data?.districts?.find(({ id }) => id === details?.districtId)
  return (
    <>
      <FocusBox shown={formOpen}>
        {formOpen ? (
          <Card title={t('buyer.title')} className={styles.card}>
            <BuyerProfileForm
              accountName={accountName}
              profile={saved}
              onDone={finish}
              onCancel={saved ? () => setEditing(false) : undefined}
            />
          </Card>
        ) : (
          <Card title={t('buyer.title')}>
            {justSaved && <Alert tone="success">{t('profile.saved')}</Alert>}
            <dl className={styles.details}>
              <dt>{t('buyer.view.businessName')}</dt>
              <dd>{details?.businessName ?? t('buyer.notGiven')}</dd>
              <dt>{t('buyer.district')}</dt>
              <dd>{nameIn(district, i18n.language) || '…'}</dd>
              <dt>{t('buyer.view.phone')}</dt>
              <dd>{details?.phone ?? t('buyer.notGiven')}</dd>
            </dl>
            <Button variant="secondary" onClick={edit}>
              {t('buyer.edit')}
            </Button>
          </Card>
        )}
      </FocusBox>
      {!formOpen && (
        <OwnVerificationCard
          role="BUYER"
          verification={saved.verification}
          hasPhone={Boolean(details?.phone)}
          ask={ask}
          onAddPhone={edit}
        />
      )}
    </>
  )
}
