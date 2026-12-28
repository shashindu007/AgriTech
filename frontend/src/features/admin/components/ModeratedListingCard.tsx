import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert, Button, Card } from '../../../components/ui'
import type { ListingAction, ModeratedListing, Moderation } from '../api/moderationQueries'
import { listingName } from './listingName'
import { ModerationForm } from './ModerationForm'
import { ReportDetails } from './ReportDetails'
import styles from './Verification.module.css'

type ModeratedListingCardProps = {
  item: ModeratedListing
  saving: boolean
  onModerate: (moderation: Moderation) => void
}

/** A listing with its seller, and what an administrator can do with it (ATC-093). */
export function ModeratedListingCard({
  item,
  saving,
  onModerate,
}: Readonly<ModeratedListingCardProps>) {
  const { t, i18n } = useTranslation('admin')
  const [step, setStep] = useState<ListingAction | null>(null)
  const { listing, user } = item

  const actions: ListingAction[] = [
    ...(item.canShowAgain ? (['SHOW_AGAIN'] as const) : []),
    ...(item.canHide ? (['HIDE_LISTING'] as const) : []),
    ...(item.canRemove ? (['REMOVE_LISTING'] as const) : []),
  ]

  return (
    <Card title={listing ? listingName(listing, i18n.language) : ''}>
      <ReportDetails user={user} listing={listing} />
      {user?.suspended && <Alert tone="warning">{t('moderation.alreadySuspended')}</Alert>}
      {item.own && <Alert tone="warning">{t('moderation.ownListing')}</Alert>}
      {step === null && actions.length > 0 && (
        <div className={styles.buttons}>
          {actions.map((action) => (
            <Button key={action} variant="secondary" onClick={() => setStep(action)}>
              {t(`moderation.action.${action}`)}
            </Button>
          ))}
        </div>
      )}
      {step !== null && (
        <ModerationForm
          action={step}
          saving={saving}
          userHint="reasonForFarmer"
          onSubmit={(reason) =>
            onModerate({ about: 'LISTING', id: listing?.id ?? 0, action: step, reason })
          }
          onCancel={() => setStep(null)}
        />
      )}
    </Card>
  )
}
