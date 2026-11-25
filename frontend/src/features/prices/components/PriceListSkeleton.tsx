import { useTranslation } from 'react-i18next'
import { Card, Tile } from '../../../components/ui'
import styles from './PriceListSkeleton.module.css'

const ROWS = [1, 2, 3, 4]

/**
 * Grey placeholder rows while prices load, in the same shape as the real list, so the page
 * does not jump when the data arrives. Screen readers hear the loading text instead.
 */
export function PriceListSkeleton() {
  const { t } = useTranslation('prices')

  return (
    <Card aria-busy="true">
      <p role="status" className="visually-hidden">
        {t('state.loading')}
      </p>
      <div className={styles.rows} aria-hidden="true">
        {ROWS.map((row) => (
          <Tile key={row}>
            <span className={styles.circle} />
            <span className={styles.line} />
            <span className={styles.price} />
          </Tile>
        ))}
      </div>
    </Card>
  )
}
