import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Chip } from '../../../components/ui'
import { formatRupees } from '../../../lib/format'
import { nameIn, type TranslatedNames } from '../../../lib/names'
import { useRecordActivity, useRecordFertilizer } from '../api/mutations'
import { useActivities, type CropCycle, type FarmActivity } from '../api/queries'
import { ActivityForm } from './ActivityForm'
import styles from './ActivityPanel.module.css'
import { FertilizerForm } from './FertilizerForm'
import { formatQuantity } from '../../../lib/quantity'
import { RecordPanel } from './RecordPanel'

type Fertilizer = NonNullable<FarmActivity['fertilizer']>
type ActivityPanelProps = { cycle: CropCycle; onClose: () => void }

/**
 * The work done for a crop, the latest first, and the forms to add more to an active one:
 * farm work (ATC-018) or used fertilizer (ATC-019).
 */
export function ActivityPanel({ cycle, onClose }: Readonly<ActivityPanelProps>) {
  const { t, i18n } = useTranslation('crops')
  const id = cycle.id ?? 0
  const activities = useActivities(id)
  const work = useRecordActivity(id)
  const fertilizer = useRecordFertilizer(id)
  const [form, setForm] = useState<'work' | 'fertilizer'>('work')
  const save = form === 'work' ? work : fertilizer

  const openForm = (next: typeof form) => {
    // The message of the last save belongs to the other form
    work.reset()
    fertilizer.reset()
    setForm(next)
  }

  const amount = (value: number, unit?: TranslatedNames | null) =>
    `${formatQuantity(value)} ${nameIn(unit, i18n.language)}`

  /** What was used: "Urea · 25 Kilogram · Rs 1,500" */
  const used = ({ productName, quantity, unit, costLkr }: Fertilizer) =>
    [productName, amount(quantity ?? 0, unit), costLkr != null && formatRupees(costLkr)]
      .filter(Boolean)
      .join(' · ')

  const rows = activities.data?.map((activity) => ({
    id: activity.id ?? 0,
    title: t(`activity.${activity.activityType ?? 'OTHER'}`),
    date: activity.activityDate ?? '',
    lines: [
      activity.waterAmount != null && amount(activity.waterAmount, activity.waterUnit),
      activity.fertilizer && used(activity.fertilizer),
      activity.notes,
    ].filter((line) => typeof line === 'string'),
  }))

  return (
    <RecordPanel
      texts="activity"
      rows={rows}
      loadFailed={activities.isError}
      save={save}
      photos={{ cycleId: id, of: 'activityId' }}
      active={cycle.status === 'ACTIVE'}
      onClose={onClose}
    >
      <div className={styles.choice} role="group" aria-label={t('activity.add')}>
        <Chip selected={form === 'work'} onClick={() => openForm('work')}>
          {t('activity.title')}
        </Chip>
        <Chip selected={form === 'fertilizer'} onClick={() => openForm('fertilizer')}>
          {t('fertilizer.title')}
        </Chip>
      </div>
      {/* The key empties the form after each save */}
      {form === 'work' ? (
        <ActivityForm
          key={work.data?.id ?? 'first'}
          onSave={(values) => work.mutate(values)}
          onClose={onClose}
          pending={work.isPending}
        />
      ) : (
        <FertilizerForm
          key={fertilizer.data?.id ?? 'first'}
          onSave={(values) => fertilizer.mutate(values)}
          onClose={onClose}
          pending={fertilizer.isPending}
        />
      )}
    </RecordPanel>
  )
}
