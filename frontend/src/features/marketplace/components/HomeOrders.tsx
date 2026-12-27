import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Alert, Button, Card, Tile } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import { useMyOrders, type OrderStatus } from '../api/queries'
import styles from './HomeOrders.module.css'
import { OrderStatusBadge } from './OrderFacts'

/** A card shows only the first rows; the full list is on the My orders page */
const ROWS = 3

const isInProgress = (status: OrderStatus | undefined) =>
  status !== 'COMPLETED' && status !== 'CANCELLED'

/** Orders that are not completed or cancelled, on Home (ATC-070). */
export function HomeOrders() {
  const { t, i18n } = useTranslation('marketplace')
  const { data, error, refetch } = useMyOrders(undefined, 0)
  // The server counts all orders; the rows come from the newest page only
  const count = (data?.counts ?? [])
    .filter((each) => isInProgress(each.status))
    .reduce((sum, each) => sum + (each.count ?? 0), 0)
  const rows = (data?.items ?? []).filter((order) => isInProgress(order.status)).slice(0, ROWS)

  return (
    <Card
      title={t('home.title')}
      action={
        <Link to="/market/orders" className={styles.link}>
          {t('home.all')}
        </Link>
      }
    >
      <div className={styles.body}>
        {error && (
          <Alert tone="error" title={t('orders.errorTitle')}>
            <p>{t(data ? 'orders.reloadError' : 'page.loadErrorText')}</p>
            <Button variant="secondary" onClick={() => void refetch()}>
              {t('page.retry')}
            </Button>
          </Alert>
        )}
        {!data && !error && <p role="status">{t('page.loading')}</p>}
        {data && <p>{count === 0 ? t('home.empty') : t('home.count', { count })}</p>}
        {rows.length > 0 && (
          <ul className={styles.list}>
            {rows.map((order) => {
              const crop = nameIn(order.crop, i18n.language)
              return (
                <li key={order.id}>
                  <Tile className={styles.row}>
                    <span className={styles.crop}>{crop}</span>
                    <OrderStatusBadge status={order.status ?? 'OFFER_ACCEPTED'} />
                    <Link
                      to={`/market/orders/${String(order.id)}`}
                      className={styles.link}
                      aria-label={t('orders.openFor', { crop })}
                    >
                      {t('orders.open')}
                    </Link>
                  </Tile>
                </li>
              )
            })}
          </ul>
        )}
      </div>
    </Card>
  )
}
