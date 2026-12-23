import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button } from '../../../components/ui'
import { useChangeListingStatus, type StatusChange } from '../api/mutations'
import type { Listing } from '../api/queries'
import styles from './ListingCard.module.css'
import { ListingEditForm } from './ListingEditForm'

/**
 * Publish, pause, edit and close a listing (ATC-056). Closing cannot be undone, so it asks first.
 * A listing that is sold out, closed or removed has no buttons.
 */
export function ListingActions({ listing }: Readonly<{ listing: Listing }>) {
  const { t } = useTranslation('marketplace')
  const change = useChangeListingStatus(listing.id ?? 0)
  const [open, setOpen] = useState<'edit' | 'close'>()
  const status = listing.status

  if (status !== 'DRAFT' && status !== 'ACTIVE' && status !== 'PAUSED') return null

  const show = (next: typeof open) => {
    // The message of the last try does not belong to the next step
    change.reset()
    setOpen(next)
  }
  const moveTo = (next: StatusChange['status']) =>
    change.mutate({ status: next, version: listing.version ?? 0 })

  const problemKey = () => {
    const code = change.error instanceof ApiError ? change.error.status : 0
    // The only value the server can refuse here is a ready date that has passed
    if (code === 400) return 'readyDatePassed'
    if (code === 404) return 'listingNotFound'
    if (change.error instanceof ApiError && change.error.code === 'CROP_FINISHED') {
      return 'cropFinished'
    }
    if (code === 409) return 'changed'
    return 'saveFailed'
  }
  const problem = change.isError && <Alert tone="error">{t(`problem.${problemKey()}`)}</Alert>

  if (open === 'edit') return <ListingEditForm listing={listing} onDone={() => show(undefined)} />

  if (open === 'close') {
    return (
      <>
        <Alert tone="warning">
          {t(listing.listingKind === 'PLANNED' ? 'change.closePlanned' : 'change.closeHarvested')}
        </Alert>
        {problem}
        <div className={styles.actions}>
          <Button onClick={() => moveTo('CLOSED')} disabled={change.isPending}>
            {change.isPending ? t('listing.saving') : t('change.closeConfirm')}
          </Button>
          <Button variant="secondary" onClick={() => show(undefined)} disabled={change.isPending}>
            {t('change.keep')}
          </Button>
        </div>
      </>
    )
  }

  return (
    <>
      {problem}
      <div className={styles.actions}>
        {status === 'ACTIVE' ? (
          <Button variant="secondary" onClick={() => moveTo('PAUSED')} disabled={change.isPending}>
            {t('change.pause')}
          </Button>
        ) : (
          <Button onClick={() => moveTo('ACTIVE')} disabled={change.isPending}>
            {t(status === 'PAUSED' ? 'change.publishAgain' : 'change.publish')}
          </Button>
        )}
        <Button variant="secondary" onClick={() => show('edit')} disabled={change.isPending}>
          {t('change.edit')}
        </Button>
        <Button variant="secondary" onClick={() => show('close')} disabled={change.isPending}>
          {t('change.close')}
        </Button>
      </div>
    </>
  )
}
