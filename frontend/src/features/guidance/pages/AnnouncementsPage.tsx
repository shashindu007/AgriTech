import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { useActiveDistricts } from '../../../components/form'
import { Alert, Button, Card, EmptyState, PageHeader } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { useAnnouncements, type Announcement } from '../api/announcements'
import styles from '../components/Announcements.module.css'
import { useAudience } from '../hooks/useAudience'

/**
 * Official announcements for the signed-in user (ATC-095). The server chooses them from the user's
 * role and district.
 */
export function AnnouncementsPage() {
  const { t } = useTranslation('announcements')
  const announcements = useAnnouncements()
  // The names of the districts in "For: ...". Without them the text leaves the names out.
  const districts = useActiveDistricts()
  const { data, error } = announcements

  const content = () => {
    if (error instanceof ApiError && (error.status === 401 || error.status === 403)) {
      return (
        <Alert tone="error" title={t('list.signInTitle')}>
          {t('list.signInText')}
        </Alert>
      )
    }
    return (
      <>
        {(error || districts.isError) && (
          <div className={styles.failed}>
            <Alert tone="error" title={t('list.errorTitle')}>
              {t(data ? 'list.errorOldText' : 'list.errorText')}
            </Alert>
            <Button
              variant="secondary"
              onClick={() =>
                [announcements, districts]
                  .filter((query) => query.isError)
                  .forEach((query) => void query.refetch())
              }
            >
              {t('list.retry')}
            </Button>
          </div>
        )}
        {announcements.isPending && (
          <p role="status" className={styles.quiet}>
            {t('list.loading')}
          </p>
        )}
        {data?.length === 0 && (
          <EmptyState title={t('list.emptyTitle')} text={t('list.emptyText')} />
        )}
        {data && data.length > 0 && (
          <ul className={styles.list}>
            {data.map((announcement) => (
              <li key={announcement.id}>
                <AnnouncementCard announcement={announcement} />
              </li>
            ))}
          </ul>
        )}
      </>
    )
  }

  return (
    <div className={styles.page}>
      <PageHeader title={t('list.title')} subtitle={t('list.intro')} />
      {content()}
    </div>
  )
}

function AnnouncementCard({ announcement }: Readonly<{ announcement: Announcement }>) {
  const { t, i18n } = useTranslation('announcements')
  const audience = useAudience()
  const sinhala = i18n.language === 'si'
  return (
    <Card title={sinhala ? announcement.titleSi : announcement.titleEn}>
      <div className={styles.card}>
        {i18n.language === 'ta' && <p className={styles.quiet}>{t('list.noTamil')}</p>}
        <p className={styles.text} lang={sinhala ? 'si' : 'en'}>
          {sinhala ? announcement.textSi : announcement.textEn}
        </p>
        <p className={styles.quiet}>
          {t('list.for', {
            audience: audience(announcement.role, announcement.districtIds),
            date: formatReportDate(announcement.endsOn ?? ''),
          })}
        </p>
      </div>
    </Card>
  )
}
