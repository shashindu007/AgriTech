import { useTranslation } from 'react-i18next'
import { Link, useLocation } from 'react-router'
import { Photo } from '../../../components/files'
import { Card } from '../../../components/ui'
import type { Supply } from '../api/supplies'
import styles from './Products.module.css'
import { StockBadge, SupplyFacts, SupplyKind } from './SupplyFacts'

/** A product in the search of farm supplies (ATC-080). It leads to the page of the product. */
export function SupplyCard({ product }: Readonly<{ product: Supply }>) {
  const { t } = useTranslation('inputshop')
  const { search } = useLocation()
  const { name = '', dealer } = product

  return (
    <Card title={name} action={<StockBadge product={product} />} className={styles.card}>
      <SupplyKind product={product} />
      {product.photoUrl && (
        <Photo src={product.photoUrl} alt={t('supplies.photoAlt', { name })} loading="lazy" />
      )}
      <SupplyFacts product={product} />
      <p className={styles.description}>{product.description}</p>
      <p className={styles.text}>
        {t('supplies.soldBy')}{' '}
        {dealer?.hasShop ? (
          <Link to={`/shops/${String(dealer.id)}`} className={styles.shopLink}>
            {dealer.businessName}
          </Link>
        ) : (
          dealer?.businessName
        )}
      </p>
      <Link
        to={`/supplies/${String(product.id)}`}
        // The way back keeps the filters and the page
        state={{ supplySearch: search }}
        className={styles.shopLink}
        aria-label={t('supplies.openFor', { name })}
      >
        {t('supplies.open')}
      </Link>
    </Card>
  )
}
