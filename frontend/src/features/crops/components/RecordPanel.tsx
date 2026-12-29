import { useState, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button, CardSubheading, Tile } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { problemKey } from './cropProblem'
import { PhotosLoadError, RecordPhotos } from './RecordPhotos'
import styles from './RecordPanel.module.css'

/** A crop can have records every day, so only the latest are shown at first. */
const SHOWN_FIRST = 5

/** One saved record: what, when, and more lines such as an amount or notes. */
export type RecordRow = { id: number; title: string; date: string; lines: string[] }

type RecordPanelProps = {
  /** Which texts of crops.json to use */
  texts: 'activity' | 'expense' | 'harvest'
  /** The latest first; undefined while loading or when loading failed */
  rows: RecordRow[] | undefined
  loadFailed: boolean
  /** The last save */
  save: { isSuccess: boolean; error: unknown }
  /** Work and harvests can have photos (ATC-023): of which crop, and what the rows are */
  photos?: { cycleId: number; of: 'activityId' | 'harvestId' }
  /** A finished crop shows its records, but takes no more */
  active: boolean
  onClose: () => void
  /** The form to add a record */
  children: ReactNode
}

/** Records of a crop inside its card, with a form to add more (ATC-018 to ATC-023). */
export function RecordPanel({
  texts,
  rows,
  loadFailed,
  save,
  photos,
  active,
  onClose,
  children,
}: Readonly<RecordPanelProps>) {
  const { t } = useTranslation('crops')
  const [showAll, setShowAll] = useState(false)
  const all = rows ?? []
  const shown = showAll ? all : all.slice(0, SHOWN_FIRST)

  const problem = () => {
    if (save.error instanceof ApiError && save.error.status === 409) return t(`${texts}.finished`)
    const key = problemKey(save.error)
    return key === 'saveFailed' ? t(`${texts}.saveFailed`) : t(`problem.${key}`)
  }

  return (
    <Tile className={styles.panel}>
      <CardSubheading className={styles.title}>{t(`${texts}.title`)}</CardSubheading>
      {!rows && !loadFailed && <p role="status">{t(`${texts}.loading`)}</p>}
      {loadFailed && <Alert tone="error">{t(`${texts}.loadError`)}</Alert>}
      {photos && all.length > 0 && <PhotosLoadError cycleId={photos.cycleId} />}
      {rows?.length === 0 && <p>{t(active ? `${texts}.empty` : `${texts}.emptyFinished`)}</p>}
      {shown.length > 0 && (
        <ul className={styles.list}>
          {shown.map((row) => (
            <li key={row.id}>
              <span className={styles.name}>{row.title}</span>
              <span className={styles.date}>{formatReportDate(row.date)}</span>
              {row.lines.map((line) => (
                <span key={line} className={styles.more}>
                  {line}
                </span>
              ))}
              {photos && (
                <RecordPhotos
                  cycleId={photos.cycleId}
                  record={{ [photos.of]: row.id }}
                  name={`${row.title}, ${formatReportDate(row.date)}`}
                  active={active}
                />
              )}
            </li>
          ))}
        </ul>
      )}
      {all.length > shown.length && (
        <Button variant="secondary" className={styles.start} onClick={() => setShowAll(true)}>
          {t('activity.showAll', { total: all.length })}
        </Button>
      )}
      {save.error != null && <Alert tone="error">{problem()}</Alert>}
      {save.isSuccess && <p role="status">{t(`${texts}.saved`)}</p>}
      {active ? (
        children
      ) : (
        <Button variant="secondary" className={styles.start} onClick={onClose}>
          {t('stage.close')}
        </Button>
      )}
    </Tile>
  )
}
