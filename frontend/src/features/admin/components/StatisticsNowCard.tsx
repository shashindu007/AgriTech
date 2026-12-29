import { useTranslation } from 'react-i18next'
import { Card } from '../../../components/ui'
import { formatRupees } from '../../../lib/format'
import { formatQuantity } from '../../../lib/quantity'
import type { StatisticsNow } from '../api/statisticsQueries'
import styles from './Statistics.module.css'
import { StatTile } from './StatTile'

const ROLES = ['FARMER', 'BUYER', 'DEALER', 'OFFICER', 'ADMIN'] as const

/** What is true at this moment, whatever period is chosen. */
export function StatisticsNowCard({ now }: Readonly<{ now: StatisticsNow }>) {
  const { t } = useTranslation('admin')
  const count = (value?: number) => formatQuantity(value ?? 0)

  return (
    <Card title={t('statistics.now')}>
      <dl className={styles.stats}>
        <StatTile
          label={t('statistics.accounts')}
          value={count(now.accounts?.total)}
          note={t('statistics.accountsNote')}
        />
        <StatTile
          label={t('statistics.crops')}
          value={count(now.growingCrops)}
          note={t('statistics.cropsNote')}
        />
        <StatTile
          label={t('statistics.listings')}
          value={count(now.listings)}
          note={t('statistics.listingsNote')}
        />
        <StatTile
          label={t('statistics.openOrders')}
          value={count(now.openOrders)}
          note={t('statistics.openOrdersNote')}
        />
        <StatTile
          label={t('statistics.agreedValue')}
          value={formatRupees(now.openOrdersValue ?? 0)}
          note={t('statistics.agreedValueNote')}
        />
        <StatTile
          label={t('statistics.alerts')}
          value={count(now.weatherAlerts)}
          note={t('statistics.alertsNote')}
        />
      </dl>
      <h3 className={styles.heading}>{t('statistics.byRole')}</h3>
      <dl className={styles.roles}>
        {ROLES.map((role) => (
          <div key={role}>
            <dt>{t(`moderation.role.${role}`)}</dt>
            <dd>{count(now.accounts?.byRole?.[role])}</dd>
          </div>
        ))}
      </dl>
      <p className={styles.quiet}>{t('statistics.byRoleNote')}</p>
    </Card>
  )
}
