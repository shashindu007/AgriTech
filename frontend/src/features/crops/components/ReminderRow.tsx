import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Badge, Button, Tile } from '../../../components/ui'
import { formatReportDate, formatUpdatedAt } from '../../../lib/format'
import type { ReminderAction } from '../api/reminderMutations'
import type { Reminder } from '../api/reminderQueries'
import styles from './ReminderRow.module.css'
import { placeText } from './reminderText'

type ReminderRowProps = {
  reminder: Reminder
  late?: boolean
  /** The user came here for this one, from a notification */
  pointedAt?: boolean
  /** A change is being saved, so no button works */
  pending: boolean
  onAction: (action: ReminderAction['action']) => void
  onEdit: () => void
}

/** Runs once, when the row appears */
const bringIntoView = (row: HTMLLIElement | null) => row?.scrollIntoView?.({ block: 'center' })

/** One reminder (ATC-036), like the "This week" card on Home: time, work, crop and plot. */
export function ReminderRow({
  reminder,
  late = false,
  pointedAt = false,
  pending,
  onAction,
  onEdit,
}: Readonly<ReminderRowProps>) {
  const { t, i18n } = useTranslation('reminders')
  const [removing, setRemoving] = useState(false)
  const type = t(`type.${reminder.reminderType ?? 'OTHER'}`)
  const place = placeText(reminder, i18n.language)
  const every = reminder.repeatEveryDays
  const open = reminder.status === 'OPEN'

  const repeatText = () => {
    if (every == null) return undefined
    const rule =
      every === 1
        ? t('repeat.day')
        : every === 7
          ? t('repeat.week')
          : t('row.everyDays', { days: every })
    return reminder.repeatUntil
      ? `${rule} ${t('row.until', { date: formatReportDate(reminder.repeatUntil) })}`
      : rule
  }
  const details = [reminder.title && reminder.reminderType !== 'OTHER' && type, place, repeatText()]

  return (
    <li ref={pointedAt ? bringIntoView : undefined}>
      <Tile className={pointedAt ? `${styles.row} ${styles.pointedAt}` : styles.row}>
        <p className={styles.time}>
          {formatUpdatedAt(reminder.dueAt ?? '')}
          {late && <Badge tone="alert">{t('group.late')}</Badge>}
        </p>
        <p className={styles.work}>{reminder.title ?? type}</p>
        {details.some(Boolean) && (
          <p className={styles.details}>{details.filter(Boolean).join(' · ')}</p>
        )}
        {open && reminder.placeInUse === false && (
          <p className={styles.details}>{t('row.notInUse')}</p>
        )}
        {open && !removing && (
          <div className={styles.buttons}>
            <Button disabled={pending} onClick={() => onAction('done')}>
              {t('row.done')}
            </Button>
            {every != null && (
              <Button variant="secondary" disabled={pending} onClick={() => onAction('skip')}>
                {t('row.skip')}
              </Button>
            )}
            <Button variant="secondary" disabled={pending} onClick={onEdit}>
              {t('row.edit')}
            </Button>
            <Button variant="secondary" disabled={pending} onClick={() => setRemoving(true)}>
              {t('row.remove')}
            </Button>
          </div>
        )}
        {open && removing && (
          <div role="group" aria-label={t('row.remove')} className={styles.confirm}>
            <p>{every == null ? t('row.confirm') : t('row.confirmRepeat')}</p>
            <div className={styles.buttons}>
              <Button disabled={pending} onClick={() => onAction('remove')}>
                {t('row.confirmYes')}
              </Button>
              <Button variant="secondary" disabled={pending} onClick={() => setRemoving(false)}>
                {t('row.confirmNo')}
              </Button>
            </div>
          </div>
        )}
      </Tile>
    </li>
  )
}
