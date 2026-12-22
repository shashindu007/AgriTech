import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { useActiveUnits } from '../../../components/form'
import { Alert, Button, Card, Chip } from '../../../components/ui'
import { useCreateListing } from '../api/mutations'
import { useListingSources } from '../api/queries'
import { HarvestListingForm } from './HarvestListingForm'
import styles from './ListingForm.module.css'
import { PlannedListingForm } from './PlannedListingForm'

/** What a failed save means for the farmer: a key in marketplace.json (problem.*). */
function problemKey(error: unknown) {
  if (error instanceof ApiError) {
    if (error.status === 400) return 'checkFields'
    if (error.status === 404) return 'notFound'
    if (error.status === 409) return 'notEnough'
  }
  return 'saveFailed'
}

/** The form for a new listing in its card, connected to the server (ATC-054). */
export function ListingEditor({ onDone }: Readonly<{ onDone: () => void }>) {
  const { t } = useTranslation('marketplace')
  const sources = useListingSources()
  // Asked here, so the planned form can fill in the unit as soon as it opens
  const units = useActiveUnits()
  const countUnits = (units.data ?? [])
    .filter((unit) => unit.kind === 'COUNT')
    .map((unit) => String(unit.id))
  const create = useCreateListing()
  const [chosenKind, setChosenKind] = useState<'harvest' | 'planned'>()

  const content = () => {
    // When only a reload fails, the form stays with what the farmer typed
    if (sources.isError && !sources.data) {
      return (
        <>
          <Alert tone="error">{t('listing.sourcesError')}</Alert>
          <Button variant="secondary" onClick={() => void sources.refetch()}>
            {t('page.retry')}
          </Button>
        </>
      )
    }
    if (!sources.data) return <p role="status">{t('page.loading')}</p>

    const harvests = sources.data.harvests ?? []
    const crops = sources.data.crops ?? []
    const kind = chosenKind ?? (harvests.length > 0 || crops.length === 0 ? 'harvest' : 'planned')
    const choose = (next: typeof kind) => {
      // The message of the last save belongs to the other form
      create.reset()
      setChosenKind(next)
    }
    const form = {
      onSave: (listing: Parameters<typeof create.mutate>[0]) =>
        create.mutate(listing, { onSuccess: onDone }),
      onCancel: onDone,
      pending: create.isPending,
      countUnits,
    }
    const nothing = (text: string) => (
      <>
        <p className={styles.note}>{text}</p>
        <div className={styles.buttons}>
          <Button variant="secondary" onClick={onDone}>
            {t('listing.cancel')}
          </Button>
        </div>
      </>
    )

    const plannedForm = () => {
      if (crops.length === 0) return nothing(t('listing.noCrops'))
      // Without units the form is not opened: its unit drop-down would ask for them again, which
      // closes and opens the form without end
      if (units.isError && !units.data) {
        return (
          <>
            <Alert tone="error">{t('listing.unitsError')}</Alert>
            <div className={styles.buttons}>
              <Button variant="secondary" onClick={() => void units.refetch()}>
                {t('page.retry')}
              </Button>
              <Button variant="secondary" onClick={onDone}>
                {t('listing.cancel')}
              </Button>
            </div>
          </>
        )
      }
      if (units.isPending) return <p role="status">{t('page.loading')}</p>
      return <PlannedListingForm crops={crops} {...form} />
    }

    return (
      <>
        <div className={styles.choice} role="group" aria-label={t('listing.kind')}>
          <Chip selected={kind === 'harvest'} onClick={() => choose('harvest')}>
            {t('listing.HARVESTED')}
          </Chip>
          <Chip selected={kind === 'planned'} onClick={() => choose('planned')}>
            {t('listing.PLANNED')}
          </Chip>
        </div>
        {create.isError && <Alert tone="error">{t(`problem.${problemKey(create.error)}`)}</Alert>}
        {kind === 'harvest' &&
          (harvests.length > 0 ? (
            <HarvestListingForm harvests={harvests} {...form} />
          ) : (
            nothing(t('listing.noHarvests'))
          ))}
        {kind === 'planned' && plannedForm()}
      </>
    )
  }

  return (
    <Card title={t('listing.formTitle')} className={styles.card}>
      {content()}
    </Card>
  )
}
