import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Photo } from '../../../components/files'
import { Badge, Card, Tile } from '../../../components/ui'
import { formatRupees } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { Supply } from '../api/supplies'
import styles from './Products.module.css'

const STOCK_TONE = { IN_STOCK: 'green', LOW: 'alert', OUT: 'neutral' } as const

/**
 * A product in the search of farm supplies (ATC-080). Crops are named only when an administrator
 * checked them; otherwise the card says nothing about crops.
 */
export function SupplyCard({ product }: Readonly<{ product: Supply }>) {
  const { t, i18n } = useTranslation('inputshop')
  const { name = '', stockStatus = 'IN_STOCK', suitableCrops = [], dealer } = product
  const inLanguage = (item: Parameters<typeof nameIn>[0]) => nameIn(item, i18n.language)

  const facts = [
    {
      label: t('supplies.package'),
      value: `${formatQuantity(product.packageSize ?? 0)} ${inLanguage(product.packageUnit)}`,
    },
    { label: t('supplies.price'), value: formatRupees(product.priceLkr ?? 0) },
    { label: t('supplies.district'), value: inLanguage(dealer?.district) },
  ]

  return (
    <Card
      title={name}
      action={<Badge tone={STOCK_TONE[stockStatus]}>{t(`supplies.stock.${stockStatus}`)}</Badge>}
      className={styles.card}
    >
      <p className={styles.text}>
        {[inLanguage(product.category), product.brand].filter(Boolean).join(' · ')}
      </p>
      {product.photoUrl && (
        <Photo src={product.photoUrl} alt={t('supplies.photoAlt', { name })} loading="lazy" />
      )}
      <Tile>
        <dl className={styles.facts}>
          {facts.map((fact) => (
            <div key={fact.label}>
              <dt>{fact.label}</dt>
              <dd>{fact.value}</dd>
            </div>
          ))}
        </dl>
      </Tile>
      {suitableCrops.length > 0 && (
        <p className={styles.text}>
          {t('supplies.suitable', { crops: suitableCrops.map(inLanguage).join(', ') })}
        </p>
      )}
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
    </Card>
  )
}
