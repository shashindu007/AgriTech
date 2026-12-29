import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button, EmptyState, PageHeader, Pager } from '../../../components/ui'
import { formatUpdatedAt } from '../../../lib/format'
import { isNoAccess } from '../../../lib/queryProblems'
import { useMarkRead, useNotifications, useUnreadCount } from '../api/notifications'
import { notificationText } from '../components/notificationText'
import styles from './NotificationsPage.module.css'

/** Everything the user was told, the newest first (ATC-085). A tap opens the related record. */
export function NotificationsPage() {
  const { t, i18n } = useTranslation('notifications')
  const [page, setPage] = useState(0)
  const list = useNotifications(page)
  const unread = useUnreadCount()
  const markRead = useMarkRead()

  const items = list.data?.items ?? []
  const newest = page === 0 ? items[0]?.id : undefined

  return (
    <div className={styles.page}>
      <PageHeader
        title={t('page.title')}
        actions={
          unread > 0 && newest !== undefined ? (
            <Button
              variant="secondary"
              disabled={markRead.isPending}
              onClick={() => markRead.mutate({ upToId: newest })}
            >
              {t('page.markAll')}
            </Button>
          ) : undefined
        }
      />
      {markRead.isError && <Alert tone="error">{t('page.markError')}</Alert>}
      <OldDataNotice queries={[list]} />
      {content()}
      <Link to="/notifications/settings" className={styles.settings}>
        {t('settings.link')}
      </Link>
    </div>
  )

  function content() {
    if (!list.data || isNoAccess(list.error)) {
      return list.isError ? (
        <Alert tone="error" title={t('page.loadErrorTitle')}>
          <p>{t('page.loadErrorText')}</p>
          <Button variant="secondary" onClick={() => void list.refetch()}>
            {t('page.retry')}
          </Button>
        </Alert>
      ) : (
        <p role="status">{t('page.loading')}</p>
      )
    }
    if (items.length === 0) {
      return <EmptyState title={t('page.emptyTitle')} text={t('page.emptyText')} />
    }
    const totalPages = list.data.totalPages ?? 1
    return (
      <>
        <ul className={styles.list}>
          {items.map((item) => {
            const { title, text } = notificationText(item, t, i18n.language)
            return (
              <li key={item.id}>
                <Link
                  to={item.link ?? '/'}
                  className={item.read ? styles.item : `${styles.item} ${styles.unread}`}
                  onClick={() => {
                    if (!item.read && item.id !== undefined) markRead.mutate({ id: item.id })
                  }}
                >
                  <span className={styles.title}>
                    {title}
                    {!item.read && <span className={styles.new}>{t('page.new')}</span>}
                  </span>
                  {text && <span>{text}</span>}
                  <time dateTime={item.createdAt} className={styles.time}>
                    {formatUpdatedAt(item.createdAt ?? '')}
                  </time>
                </Link>
              </li>
            )
          })}
        </ul>
        <Pager
          page={page}
          totalPages={totalPages}
          onChange={setPage}
          labels={{
            nav: t('pager.nav'),
            previous: t('pager.newer'),
            next: t('pager.older'),
            status: t('pager.status', { page: page + 1, total: totalPages }),
          }}
        />
      </>
    )
  }
}
