import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Alert, Badge, Button, Card, Tile } from '../../../components/ui'
import { formatUpdatedAt } from '../../../lib/format'
import { useOpenReminders } from '../api/reminderQueries'
import styles from './HomeReminders.module.css'
import { groupOf } from './reminderGroups'
import { placeText } from './reminderText'

/** A card shows only the first rows; the full list is on the reminders page */
const ROWS = 3

/** Late work and today's work on Home (ATC-036), the earliest first. */
export function HomeReminders() {
  const { t, i18n } = useTranslation('reminders')
  const { data, dataUpdatedAt, error, refetch } = useOpenReminders()
  const now = new Date(dataUpdatedAt)
  const due = (data ?? [])
    .map((reminder) => ({ reminder, group: groupOf(reminder, now) }))
    .filter(({ group }) => group === 'late' || group === 'today')
    .slice(0, ROWS)

  return (
    <Card
      title={t('home.title')}
      action={
        <Link to="/farm/reminders" className={styles.link}>
          {t('home.all')}
        </Link>
      }
    >
      <div className={styles.body}>
        {error && (
          <Alert tone="error" title={t('page.loadErrorTitle')}>
            <p>{t(data ? 'page.reloadError' : 'page.loadErrorText')}</p>
            <Button variant="secondary" onClick={() => void refetch()}>
              {t('page.retry')}
            </Button>
          </Alert>
        )}
        {!data && !error && <p role="status">{t('page.loading')}</p>}
        {data && due.length === 0 && <p>{t('home.empty')}</p>}
        {due.length > 0 && (
          <ul className={styles.list}>
            {due.map(({ reminder, group }) => (
              <li key={reminder.id}>
                <Tile className={styles.tile}>
                  <div className={styles.row}>
                    <p className={styles.work}>
                      {reminder.title ?? t(`type.${reminder.reminderType ?? 'OTHER'}`)}
                    </p>
                    {group === 'late' && <Badge tone="alert">{t('group.late')}</Badge>}
                  </div>
                  <p>
                    {[formatUpdatedAt(reminder.dueAt ?? ''), placeText(reminder, i18n.language)]
                      .filter(Boolean)
                      .join(' · ')}
                  </p>
                </Tile>
              </li>
            ))}
          </ul>
        )}
      </div>
    </Card>
  )
}
