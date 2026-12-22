import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button, Tile } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { useRecordActivity } from '../api/mutations'
import { useActivities, type CropCycle } from '../api/queries'
import { ActivityForm } from './ActivityForm'
import styles from './ActivityPanel.module.css'
import { problemKey } from './cropProblem'
import { formatQuantity } from './quantity'

/** A crop can have work every day, so only the latest is shown at first. */
const SHOWN_FIRST = 5

type ActivityPanelProps = { cycle: CropCycle; onClose: () => void }

/** The work done for a crop, the latest first, and a form to add more to an active one (ATC-018). */
export function ActivityPanel({ cycle, onClose }: Readonly<ActivityPanelProps>) {
  const { t, i18n } = useTranslation('crops')
  const id = cycle.id ?? 0
  const activities = useActivities(id)
  const save = useRecordActivity(id)
  const [showAll, setShowAll] = useState(false)
  const all = activities.data ?? []
  const shown = showAll ? all : all.slice(0, SHOWN_FIRST)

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
        <ActivityForm
          // Empty again after each save
          key={save.data?.id ?? 'first'}
          onSave={(values) => save.mutate(values)}
          onClose={onClose}
          pending={save.isPending}
        />
      ) : (
        <Button variant="secondary" className={styles.start} onClick={onClose}>
          {t('stage.close')}
        </Button>
      )}
    </Tile>
  )
}
