import { useId, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Badge, Tile } from '../../../components/ui'
import { formatReportDate, formatUpdatedAt } from '../../../lib/format'
import type { TimelineItem } from '../api/timelineQueries'
import styles from './TimelineEntry.module.css'
import { detailsOf, isForWholePlot, placeOfItem, titleOf } from './timelineText'

type TimelineEntryProps = { item: TimelineItem; late: boolean }

/** One entry of the farm calendar (ATC-024). A tap opens everything that is saved about it. */
export function TimelineEntry({ item, late }: Readonly<TimelineEntryProps>) {
  const { t, i18n } = useTranslation(['timeline', 'crops', 'reminders'])
  const { t: reminderT } = useTranslation('reminders')
  const [open, setOpen] = useState(false)
  const detailsId = useId()
  const { reminder } = item
  const place = placeOfItem(item, i18n.language)
  const details = open ? detailsOf(item, t, reminderT, i18n.language) : []

  const status = () => {
    if (!reminder) return null
    if (reminder.status === 'DONE') return <Badge>{t('status.done')}</Badge>
    return late ? (
      <Badge tone="alert">{t('status.late')}</Badge>
    ) : (
      <Badge tone="green">{t('status.open')}</Badge>
    )
  }

  return (
    <li>
      <Tile className={styles.entry}>
        <button
          type="button"
          className={styles.head}
          aria-expanded={open}
          aria-controls={open ? detailsId : undefined}
          onClick={() => setOpen(!open)}
        >
          <span className={styles.when}>
            {reminder ? formatUpdatedAt(item.time ?? '') : formatReportDate(item.date ?? '')}
            {' · '}
            {t(`kind.${item.kind ?? 'ACTIVITY'}`)}
          </span>
          <span className={styles.title}>{titleOf(item, t)}</span>
          {(place || reminder) && (
            <span className={styles.place}>
              {place}
              {isForWholePlot(item) && <Badge>{t('status.wholePlot')}</Badge>}
              {status()}
            </span>
          )}
          <span className={styles.arrow} aria-hidden="true">
            {open ? '▲' : '▼'}
          </span>
        </button>
        {open && (
          <div id={detailsId} className={styles.details}>
            {details.map(({ label, text }) => (
              <p key={`${label ?? ''}${text}`}>
                {label && <span className={styles.label}>{label}: </span>}
                {text}
              </p>
            ))}
            {details.length === 0 && !reminder && <p>{t('details.nothing')}</p>}
            <Link
              to={reminder ? `/farm/reminders?reminder=${String(reminder.id)}` : '/farm/crops'}
              className={styles.link}
            >
              {reminder ? t('details.openReminder') : t('details.openCrops')}
            </Link>
          </div>
        )}
      </Tile>
    </li>
  )
}
