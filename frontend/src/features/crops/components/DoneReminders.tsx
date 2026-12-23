import { useTranslation } from 'react-i18next'
import { Alert, Button } from '../../../components/ui'
import { useDoneReminders } from '../api/reminderQueries'
import { ReminderRow } from './ReminderRow'
import styles from './DoneReminders.module.css'

const nothing = () => undefined

/** The last reminders marked as done (ATC-036). Loaded only when the farmer opens this part. */
export function DoneReminders() {
  const { t } = useTranslation('reminders')
  const done = useDoneReminders()

  if (!done.data) {
    return done.isError ? (
      <>
        <Alert tone="error">{t('page.loadErrorTitle')}</Alert>
        <Button variant="secondary" onClick={() => void done.refetch()}>
          {t('page.retry')}
        </Button>
      </>
    ) : (
      <p role="status">{t('page.loading')}</p>
    )
  }
  if (done.data.length === 0) return <p>{t('page.nothingDone')}</p>
  return (
    <ul className={styles.list}>
      {done.data.map((reminder) => (
        <ReminderRow
          key={reminder.id}
          reminder={reminder}
          pending={false}
          onAction={nothing}
          onEdit={nothing}
        />
      ))}
    </ul>
  )
}
