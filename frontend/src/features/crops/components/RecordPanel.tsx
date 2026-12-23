import { useState, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button, Tile } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { problemKey } from './cropProblem'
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
  /** A finished crop shows its records, but takes no more */
  active: boolean
  onClose: () => void
  /** The form to add a record */
  children: ReactNode
}

/** Records of a crop inside its card, with a form to add more (ATC-018 to ATC-022). */
export function RecordPanel({
  texts,
  rows,
  loadFailed,
  save,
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
      <h4 className={styles.title}>{t(`${texts}.title`)}</h4>
      {!rows && !loadFailed && <p role="status">{t(`${texts}.loading`)}</p>}
      {loadFailed && <Alert tone="error">{t(`${texts}.loadError`)}</Alert>}
      {rows?.length === 0 && <p>{t(`${texts}.empty`)}</p>}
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
