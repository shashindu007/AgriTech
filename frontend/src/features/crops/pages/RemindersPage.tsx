import { useState, type ComponentType } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, EmptyState, PageHeader } from '../../../components/ui'
import { formatUpdatedAt } from '../../../lib/format'
import { useReminderAction, type ReminderAction } from '../api/reminderMutations'
import { useOpenReminders, type Reminder } from '../api/reminderQueries'
import { DoneReminders } from '../components/DoneReminders'
import { ReminderEditor } from '../components/ReminderEditor'
import { REMINDER_GROUPS, groupOf } from '../components/reminderGroups'
import { ReminderRow } from '../components/ReminderRow'
import { problemKey } from '../components/reminderText'
import styles from './RemindersPage.module.css'

/** The forecast for a day in a district (ATC-037). It comes from the weather feature. */
export type TaskWeatherComponent = ComponentType<{ plotId: number; dueAt: string }>

/**
 * My reminders (ATC-036): planned farm work, the late work first. The server shows each farmer
 * only their own. A notification opens this page with ?reminder=17 to point at one (ATC-085).
 */
export function RemindersPage({ TaskWeather }: Readonly<{ TaskWeather?: TaskWeatherComponent }>) {
  const { t } = useTranslation('reminders')
  const reminders = useOpenReminders()
  const act = useReminderAction()
  const [params] = useSearchParams()
  const wanted = params.has('reminder') ? Number(params.get('reminder')) : undefined
  /** The open form: a new reminder, or the one with this id. Only one at a time. */
  const [editing, setEditing] = useState<'new' | number>()
  const [showDone, setShowDone] = useState(false)
  const close = () => setEditing(undefined)
  const openForm = (form: 'new' | number) => {
    // The message of the last tap does not belong to the form
    act.reset()
    setEditing(form)
  }

  const failed = reminders.error
  const noAccess = failed instanceof ApiError && (failed.status === 401 || failed.status === 403)

  const addButton = (
    <Button withIcon onClick={() => openForm('new')}>
      {t('page.add')}
    </Button>
  )

  /** What the last tap did, with the next step */
  const notice = () => {
    if (act.isError) {
      return <Alert tone="error">{t(`problem.${problemKey(act.error)}`)}</Alert>
    }
    const action: ReminderAction['action'] | undefined = act.variables?.action
    if (!act.isSuccess || !action) return null
    const { reminder, next } = act.data
    const once = reminder?.repeatEveryDays == null
    return (
      <Alert tone="success" title={t(`notice.${action}`)}>
        {next && <p>{t('notice.next', { time: formatUpdatedAt(next.dueAt ?? '') })}</p>}
        {!next && !once && action !== 'reopen' && <p>{t('notice.lastOne')}</p>}
        {action === 'done' && (
          <div className={styles.noticeActions}>
            {once && (
              <Button
                variant="secondary"
                onClick={() => act.mutate({ id: reminder?.id ?? 0, action: 'reopen' })}
              >
                {t('notice.undo')}
              </Button>
            )}
            {reminder?.cropCycleId != null && (
              <Link to="/farm/crops" className={styles.link}>
                {t('notice.record')}
              </Link>
            )}
          </div>
        )}
      </Alert>
    )
  }

  const rows = (list: readonly Reminder[], late: boolean) =>
    list.map((reminder) =>
      editing === reminder.id ? (
        <li key={reminder.id}>
          <ReminderEditor reminder={reminder} onDone={close} />
        </li>
      ) : (
        <ReminderRow
          key={reminder.id}
          reminder={reminder}
          late={late}
          pointedAt={reminder.id === wanted}
          weather={
            TaskWeather &&
            reminder.plotId != null &&
            // Empty when the plot was removed
            reminder.districtId != null &&
            reminder.dueAt && <TaskWeather plotId={reminder.plotId} dueAt={reminder.dueAt} />
          }
          pending={act.isPending}
          onAction={(action) => act.mutate({ id: reminder.id ?? 0, action })}
          onEdit={() => openForm(reminder.id ?? 0)}
        />
      ),
    )

  const content = () => {
    if (noAccess) {
      return (
        <Alert tone="error" title={t('page.noAccessTitle')}>
          {t('page.noAccessText')}
        </Alert>
      )
    }
    if (!reminders.data) {
      return failed ? (
        <Alert tone="error" title={t('page.loadErrorTitle')}>
          <p>{t('page.loadErrorText')}</p>
          <Button variant="secondary" onClick={() => void reminders.refetch()}>
            {t('page.retry')}
          </Button>
        </Alert>
      ) : (
        <p role="status">{t('page.loading')}</p>
      )
    }
    const now = new Date(reminders.dataUpdatedAt)
    const open = reminders.data
    return (
      <>
        {wanted !== undefined && act.isIdle && !open.some(({ id }) => id === wanted) && (
          <Alert>{t('page.notOpen')}</Alert>
        )}
        {/* When only a reload fails, the list stays, but the farmer knows it may be old */}
        {failed && <Alert tone="error">{t('page.reloadError')}</Alert>}
        <div className={styles.notice}>{notice()}</div>
        {editing === 'new' && <ReminderEditor onDone={close} />}
        {open.length === 0 && editing !== 'new' && (
          <EmptyState title={t('page.emptyTitle')} text={t('page.emptyText')} action={addButton} />
        )}
        {REMINDER_GROUPS.map((group) => {
          const list = open.filter((reminder) => groupOf(reminder, now) === group)
          return (
            list.length > 0 && (
              <Card key={group} title={t(`group.${group}`)}>
                <ul className={styles.list}>{rows(list, group === 'late')}</ul>
              </Card>
            )
          )
        })}
        <Button
          variant="secondary"
          className={styles.doneButton}
          aria-expanded={showDone}
          onClick={() => setShowDone(!showDone)}
        >
          {showDone ? t('page.hideDone') : t('page.showDone')}
        </Button>
        {showDone && (
          <Card title={t('page.doneTitle')}>
            <DoneReminders />
          </Card>
        )}
      </>
    )
  }

  const showAddButton = (reminders.data?.length ?? 0) > 0 && !noAccess && editing !== 'new'
  return (
    <div className={styles.page}>
      <Link to="/farm" className={styles.link}>
        {t('page.back')}
      </Link>
      <PageHeader
        title={t('page.title')}
        subtitle={t('page.intro')}
        actions={showAddButton ? addButton : undefined}
      />
      {content()}
    </div>
  )
}
