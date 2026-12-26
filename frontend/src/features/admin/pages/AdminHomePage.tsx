import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Card, PageHeader, Tile } from '../../../components/ui'
import styles from './AdminHomePage.module.css'

/** Start of the administrator's pages (ATC-009): one link to each. */
export function AdminHomePage() {
  const { t } = useTranslation('admin')
  const pages = [
    { to: '/admin/master-lists', label: t('home.masterLists') },
    { to: '/admin/prices', label: t('home.prices') },
    { to: '/admin/guidance', label: t('home.guidance') },
    { to: '/admin/announcements', label: t('home.announcements') },
    { to: '/admin/weather', label: t('home.weather') },
    { to: '/admin/data-status', label: t('home.dataStatus') },
    { to: '/admin/audit-logs', label: t('home.auditLog') },
  ]

  return (
    <>
      <PageHeader title={t('home.title')} />
      <Card>
        <ul className={styles.list}>
          {pages.map(({ to, label }) => (
            <li key={to}>
              <Tile>
                <Link to={to} className={styles.link}>
                  {label}
                </Link>
              </Tile>
            </li>
          ))}
        </ul>
      </Card>
    </>
  )
}
