import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert, Badge, Button, Card } from '../../../components/ui'
import { formatRupees, formatUpdatedAt } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { ProductDecision, ProductReviewItem } from '../api/productReviewQueries'
import { EnlargeablePhotos } from './EnlargeablePhotos'
import { ReasonForm } from './ReasonForm'
import styles from './Verification.module.css'

const QUICK_REASONS = ['notPermitted', 'details', 'photo'] as const

type ProductReviewCardProps = {
  item: ProductReviewItem
  saving: boolean
  onDecide: (decision: ProductDecision) => void
}

/** One waiting product with everything needed to decide (ATC-084). A decision takes a second tap. */
export function ProductReviewCard({ item, saving, onDecide }: Readonly<ProductReviewCardProps>) {
  const { t, i18n } = useTranslation('admin')
  const [step, setStep] = useState<'approve' | 'reject' | null>(null)
  const product = item.product ?? {}
  const { id = 0, version = 0, name = '', photoIds = [] } = product
  const stock = t(`products.stock.${(product.stockStatus ?? 'IN_STOCK') as 'IN_STOCK'}`)

  const details = [
    { label: t('products.field.business'), value: item.businessName },
    { label: t('products.field.dealer'), value: item.dealerName },
    { label: t('products.field.brand'), value: product.brand },
    {
      label: t('products.field.package'),
      value: `${formatQuantity(product.packageSize ?? 0)} ${nameIn(product.packageUnit, i18n.language)}`,
    },
    { label: t('products.field.price'), value: formatRupees(product.priceLkr ?? 0) },
    {
      label: t('products.field.stock'),
      value: product.stockQty ? `${stock} (${formatQuantity(product.stockQty)})` : stock,
    },
    { label: t('products.field.description'), value: product.description },
  ].filter(({ value }) => value)

  return (
    <Card title={name} action={<Badge>{nameIn(product.category, i18n.language)}</Badge>}>
      {product.waitingSince && (
        <p className={styles.text}>
          {t('products.since', { date: formatUpdatedAt(product.waitingSince) })}
        </p>
      )}
      <dl className={styles.details}>
        {details.map(({ label, value }) => (
          <div key={label}>
            <dt>{label}</dt>
            <dd>{value}</dd>
          </div>
        ))}
      </dl>
      {photoIds.length > 0 ? (
        <EnlargeablePhotos
          label={t('products.photos')}
          fileIds={photoIds}
          alt={(number) => t('products.photo', { number, name })}
        />
      ) : (
        <p className={styles.text}>{t('products.noPhotos')}</p>
      )}
      {!item.businessName && <Alert tone="warning">{t('products.notVerified')}</Alert>}
      {item.own && <Alert tone="warning">{t('products.own')}</Alert>}

      {step === null && !item.own && (
        <div className={styles.buttons}>
          <Button onClick={() => setStep('approve')}>{t('products.approve')}</Button>
          <Button variant="secondary" onClick={() => setStep('reject')}>
            {t('products.reject')}
          </Button>
        </div>
      )}

      {step === 'approve' && (
        <div className={styles.step}>
          <p className={styles.question}>{t('products.confirmApprove', { name })}</p>
          <div className={styles.buttons}>
            <Button disabled={saving} onClick={() => onDecide({ id, version, action: 'approve' })}>
              {saving ? t('verification.saving') : t('products.approveYes')}
            </Button>
            <Button variant="secondary" disabled={saving} onClick={() => setStep(null)}>
              {t('verification.cancel')}
            </Button>
          </div>
        </div>
      )}

      {step === 'reject' && (
        <div className={styles.step}>
          <p className={styles.question}>{t('products.rejectTitle', { name })}</p>
          <ReasonForm
            quickReasons={QUICK_REASONS.map((key) => t(`products.quickReason.${key}`))}
            submitLabel={t('products.rejectYes', { name })}
            saving={saving}
            onSubmit={(reason) => onDecide({ id, version, action: 'reject', reason })}
            onCancel={() => setStep(null)}
          />
        </div>
      )}
    </Card>
  )
}
