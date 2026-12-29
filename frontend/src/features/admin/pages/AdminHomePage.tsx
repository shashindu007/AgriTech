import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Badge, Card, PageHeader, Tile } from '../../../components/ui'
import { useModerationCounts } from '../api/moderationQueries'
import { useWaitingProducts } from '../api/productReviewQueries'
import { useVerificationCounts } from '../api/verificationQueries'
import styles from './AdminHomePage.module.css'

/** Start of the administrator's pages (ATC-009): one link to each. */
export function AdminHomePage() {
  const { t } = useTranslation('admin')
  const counts = useVerificationCounts().data
  const waiting = (counts?.dealersAndOfficers ?? 0) + (counts?.farmers ?? 0) + (counts?.buyers ?? 0)
  const reports = useModerationCounts().data?.openCases ?? 0
  const products = useWaitingProducts(0).data?.totalItems ?? 0
  const pages = [
    {
      to: '/admin/verifications',
      label: t('home.verification'),
      note: waiting > 0 ? t('home.waiting', { count: waiting }) : undefined,
    },
    {
      to: '/admin/reports',
      label: t('home.reports'),
      note: reports > 0 ? t('home.waiting', { count: reports }) : undefined,
    },
    { to: '/admin/listings', label: t('home.listings') },
    {
      to: '/admin/products',
      label: t('home.products'),
      note: products > 0 ? t('home.waiting', { count: products }) : undefined,
    },
    { to: '/admin/master-lists', label: t('home.masterLists') },
    { to: '/admin/prices', label: t('home.prices') },
    { to: '/admin/guidance', label: t('home.guidance') },
    { to: '/admin/announcements', label: t('home.announcements') },
    { to: '/admin/weather', label: t('home.weather') },
    { to: '/admin/statistics', label: t('home.statistics') },
    { to: '/admin/data-status', label: t('home.dataStatus') },
    { to: '/admin/audit-logs', label: t('home.auditLog') },
    { to: '/admin/trades', label: t('home.trades') },
  ]

  return (
    <>
      <PageHeader title={t('home.title')} />
      <Card>
        <ul className={styles.list}>
          {pages.map(({ to, label, note }: { to: string; label: string; note?: string }) => (
            <li key={to}>
              <Tile>
                <Link to={to} className={styles.link}>
                  {label}
                </Link>
                {note && <Badge tone="alert">{note}</Badge>}
              </Tile>
            </li>
          ))}
        </ul>
      </Card>
    </>
  )
}
