import { useTranslation } from 'react-i18next'
import { Badge, Tile } from '../../../components/ui'
import { formatRupees } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { Supply } from '../api/supplies'
import styles from './Products.module.css'

const STOCK_TONE = { IN_STOCK: 'green', LOW: 'alert', OUT: 'neutral' } as const

type SupplyProps = Readonly<{ product: Supply }>

export function StockBadge({ product: { stockStatus = 'IN_STOCK' } }: SupplyProps) {
  const { t } = useTranslation('inputshop')
  return <Badge tone={STOCK_TONE[stockStatus]}>{t(`supplies.stock.${stockStatus}`)}</Badge>
}

/** The category and brand of a product. */
export function SupplyKind({ product }: SupplyProps) {
  const { i18n } = useTranslation()
  return (
    <p className={styles.text}>
      {[nameIn(product.category, i18n.language), product.brand].filter(Boolean).join(' · ')}
    </p>
  )
}

/**
 * The package, price and district of a product. Crops are named only when an administrator checked
 * them; otherwise nothing is said about crops (ATC-080).
 */
export function SupplyFacts({ product }: SupplyProps) {
  const { t, i18n } = useTranslation('inputshop')
  const inLanguage = (item: Parameters<typeof nameIn>[0]) => nameIn(item, i18n.language)
  const { suitableCrops = [], dealer } = product
  const facts = [
    {
      label: t('supplies.package'),
      value: `${formatQuantity(product.packageSize ?? 0)} ${inLanguage(product.packageUnit)}`,
    },
    { label: t('supplies.price'), value: formatRupees(product.priceLkr ?? 0) },
    { label: t('supplies.district'), value: inLanguage(dealer?.district) },
  ]
  return (
    <>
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
    </>
  )
}
