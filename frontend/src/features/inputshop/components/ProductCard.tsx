import { useTranslation } from 'react-i18next'
import { StoredPhoto } from '../../../components/files'
import { Badge, Button, Card, Tile } from '../../../components/ui'
import { formatRupees } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { Product } from '../api/products'
import styles from './Products.module.css'

const STATUS_TONE = {
  PENDING_REVIEW: 'neutral',
  ACTIVE: 'green',
  REJECTED: 'error',
  HIDDEN: 'error',
} as const

type ProductCardProps = {
  product: Product
  onEdit: () => void
  onStockAndPrice: () => void
}

/** One of the dealer's own products, with where it is in the review (ATC-078). */
export function ProductCard({ product, onEdit, onStockAndPrice }: Readonly<ProductCardProps>) {
  const { t, i18n } = useTranslation('products')
  const status = product.status ?? 'PENDING_REVIEW'
  const name = product.name ?? ''
  const stock = t(`stock.${product.stockStatus ?? 'IN_STOCK'}`)
  const facts = [
    {
      label: t('card.package'),
      value: `${formatQuantity(product.packageSize ?? 0)} ${nameIn(product.packageUnit, i18n.language)}`,
    },
    { label: t('card.price'), value: formatRupees(product.priceLkr ?? 0) },
    {
      label: t('card.stock'),
      value: product.stockQty
        ? t('card.stockWithCount', { stock, quantity: formatQuantity(product.stockQty) })
        : stock,
    },
  ]
  return (
    <Card
      title={name}
      action={<Badge tone={STATUS_TONE[status]}>{t(`status.${status}`)}</Badge>}
      className={styles.card}
    >
      <p className={styles.text}>
        {[nameIn(product.category, i18n.language), product.brand].filter(Boolean).join(' · ')}
      </p>
      <p className={styles.text}>{t(`statusText.${status}`)}</p>
      {status === 'ACTIVE' && product.stockStatus === 'OUT' && (
        <p className={styles.text}>{t('card.unavailable')}</p>
      )}
      {product.photoIds && product.photoIds.length > 0 && (
        <ul className={styles.photos}>
          {product.photoIds.map((fileId, index) => (
            <li key={fileId}>
              <StoredPhoto fileId={fileId} alt={t('card.photoAlt', { number: index + 1, name })} />
            </li>
          ))}
        </ul>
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
      <p className={styles.description}>{product.description}</p>
      <div className={styles.buttons}>
        <Button
          variant="secondary"
          onClick={onStockAndPrice}
          aria-label={t('card.stockPriceFor', { name })}
        >
          {t('card.stockPrice')}
        </Button>
        <Button variant="secondary" onClick={onEdit} aria-label={t('card.editFor', { name })}>
          {t('card.edit')}
        </Button>
      </div>
    </Card>
  )
}
