import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { useActiveDistricts } from '../../../components/form'
import { Alert, Button, Card, EmptyState, PageHeader, Pager } from '../../../components/ui'
import { useAdminAnnouncements, usePublishAnnouncement } from '../api/announcements'
import { ActionError } from '../components/ActionError'
import { AnnouncementForm } from '../components/AnnouncementForm'
import { AnnouncementRow } from '../components/AnnouncementRow'
import styles from '../components/Announcements.module.css'
import { toNewAnnouncement } from '../schemas/announcementSchemas'

/**
 * Announcements for administrators (ATC-095): publish, correct and end them. The server checks the
 * role on every request.
 */
export function AdminAnnouncementsPage() {
  const { t } = useTranslation('announcements')
  const [page, setPage] = useState(0)
  const announcements = useAdminAnnouncements(page)
  const districts = useActiveDistricts()
  const publish = usePublishAnnouncement()

  const header = <PageHeader title={t('admin.title')} subtitle={t('admin.intro')} />
  const { error } = announcements
  if (error instanceof ApiError && (error.status === 401 || error.status === 403)) {
    return (
      <div className={styles.page}>
        {header}
        <Alert tone="error" title={t('admin.noAccessTitle')}>
          {t('admin.noAccessText')}
        </Alert>
      </div>
    )
  }

  const failed = [announcements, districts].filter((query) => query.isError)
  const items = announcements.data?.items ?? []
  const totalPages = announcements.data?.totalPages ?? 0
  return (
    <div className={styles.page}>
      {header}
      {failed.length > 0 && (
        <div className={styles.failed}>
          <Alert tone="error" title={t('list.errorTitle')}>
            {t('list.errorText')}
          </Alert>
          <Button
            variant="secondary"
            onClick={() => failed.forEach((query) => void query.refetch())}
          >
            {t('list.retry')}
          </Button>
        </div>
      )}
      {(announcements.isPending || districts.isPending) && (
        <p role="status" className={styles.quiet}>
          {t('list.loading')}
        </p>
      )}
      {districts.data && (
        <Card title={t('admin.newTitle')}>
          <div className={styles.form}>
            <AnnouncementForm
              districts={districts.data}
              submitLabel={t('admin.publish')}
              pending={publish.isPending}
              onSave={async (values) => {
                await publish.mutateAsync(toNewAnnouncement(values))
                setPage(0)
              }}
            />
            {publish.isSuccess && <Alert tone="success">{t('admin.published')}</Alert>}
            <ActionError error={publish.error} />
          </div>
        </Card>
      )}
      {announcements.data && items.length === 0 && (
        <EmptyState title={t('admin.emptyTitle')} text={t('admin.emptyText')} />
      )}
      {districts.data && items.length > 0 && (
        <Card title={t('admin.listTitle')}>
          <ul className={styles.list} aria-label={t('admin.listTitle')}>
            {items.map(
              ({ id, ...announcement }) =>
                id !== undefined && (
                  <li key={id}>
                    <AnnouncementRow
                      announcement={{ ...announcement, id }}
                      districts={districts.data}
                    />
                  </li>
                ),
            )}
          </ul>
        </Card>
      )}
      <Pager
        page={page}
        totalPages={totalPages}
        onChange={setPage}
        labels={{
          nav: t('pager.label'),
          previous: t('pager.previous'),
          next: t('pager.next'),
          status: t('pager.status', { page: page + 1, total: totalPages }),
        }}
      />
    </div>
  )
}
