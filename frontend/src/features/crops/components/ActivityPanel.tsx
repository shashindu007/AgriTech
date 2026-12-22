import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button, Chip, Tile } from '../../../components/ui'
import { formatReportDate, formatRupees } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { useRecordActivity, useRecordFertilizer } from '../api/mutations'
import { useActivities, type CropCycle, type FarmActivity } from '../api/queries'
import { ActivityForm } from './ActivityForm'
import styles from './ActivityPanel.module.css'
import { problemKey } from './cropProblem'
import { FertilizerForm } from './FertilizerForm'
import { formatQuantity } from './quantity'

/** A crop can have work every day, so only the latest is shown at first. */
const SHOWN_FIRST = 5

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
  const [showAll, setShowAll] = useState(false)
  const all = activities.data ?? []
  const shown = showAll ? all : all.slice(0, SHOWN_FIRST)

  const openForm = (next: typeof form) => {
    // The message of the last save belongs to the other form
    work.reset()
    fertilizer.reset()
    setForm(next)
  }

  /** What was used: "Urea · 25 Kilogram · Rs 1,500" */
  const used = ({ productName, quantity, unit, costLkr }: Fertilizer) =>
    [
      productName,
      `${formatQuantity(quantity ?? 0)} ${nameIn(unit, i18n.language)}`,
      costLkr != null && formatRupees(costLkr),
    ]
      .filter(Boolean)
      .join(' · ')

  const problem = () => {
    if (save.error instanceof ApiError && save.error.status === 409) return t('activity.finished')
    const key = problemKey(save.error)
    return key === 'saveFailed' ? t('activity.saveFailed') : t(`problem.${key}`)
  }

  return (
    <Tile className={styles.panel}>
      <h4 className={styles.title}>{t('activity.title')}</h4>
      {activities.isPending && <p role="status">{t('activity.loading')}</p>}
      {activities.isError && <Alert tone="error">{t('activity.loadError')}</Alert>}
      {activities.data?.length === 0 && <p>{t('activity.empty')}</p>}
      {shown.length > 0 && (
        <ul className={styles.list}>
          {shown.map((activity) => (
            <li key={activity.id}>
              <span className={styles.type}>
                {t(`activity.${activity.activityType ?? 'OTHER'}`)}
              </span>
              <span className={styles.date}>{formatReportDate(activity.activityDate ?? '')}</span>
              {activity.waterAmount != null && (
                <span className={styles.more}>
                  {formatQuantity(activity.waterAmount)} {nameIn(activity.waterUnit, i18n.language)}
                </span>
              )}
              {activity.fertilizer && (
                <span className={styles.more}>{used(activity.fertilizer)}</span>
              )}
              {activity.notes && <span className={styles.more}>{activity.notes}</span>}
            </li>
          ))}
        </ul>
      )}
      {all.length > shown.length && (
        <Button variant="secondary" className={styles.start} onClick={() => setShowAll(true)}>
          {t('activity.showAll', { total: all.length })}
        </Button>
      )}
      {/* Outside the form: when the crop was finished elsewhere, the form goes but this stays */}
      {save.isError && <Alert tone="error">{problem()}</Alert>}
      {save.isSuccess && <p role="status">{t('activity.saved')}</p>}
      {cycle.status === 'ACTIVE' ? (
        <>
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
        </>
      ) : (
        <Button variant="secondary" className={styles.start} onClick={onClose}>
          {t('stage.close')}
        </Button>
      )}
    </Tile>
  )
}
