import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { BellIcon } from '../../../components/ui'
import { formatUpdatedAt } from '../../../lib/format'
import type { Reminder } from '../api/reminderQueries'
import styles from './ReminderRow.module.css'

type ReminderNoticeProps = { notice: NonNullable<Reminder['notice']> }

/** If and when we tell the farmer about this work (ATC-089), with a way to switch it on. */
export function ReminderNotice({ notice: { state, sentAt } }: Readonly<ReminderNoticeProps>) {
  const { t } = useTranslation('reminders')
  if (!state) return null
  const isOff = state === 'SWITCHED_OFF' || state === 'NOT_SENT'

  return (
    <div className={styles.notice}>
      <BellIcon />
      <div>
        <p>{t(`told.${state}`, { time: sentAt ? formatUpdatedAt(sentAt) : '' })}</p>
        {isOff && <Link to="/notifications/settings">{t('told.settings')}</Link>}
      </div>
    </div>
  )
}
