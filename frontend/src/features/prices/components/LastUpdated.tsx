import { useTranslation } from 'react-i18next'
import { formatUpdatedAt } from '../../../lib/format'
import styles from './LastUpdated.module.css'

/**
 * "Last updated: Wed 25 Nov, 10:30 am" (ATC-050): when a price in the list was last saved
 * in AgriTech Connect, in Sri Lanka time. Together with "updated daily" on each source, it
 * stops anyone from taking old prices for live ones. Shows nothing when there is no time.
 */
export function LastUpdated({ at }: Readonly<{ at?: string | null }>) {
  const { t } = useTranslation('prices')

  if (!at) {
    return null
  }

  return (
    <p className={styles.lastUpdated}>
      {t('page.lastUpdated')} <time dateTime={at}>{formatUpdatedAt(at)}</time>
    </p>
  )
}
