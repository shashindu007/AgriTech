import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router'
import { FocusBox } from '../../../components/layout/FocusBox'
import { Button, Card } from '../../../components/ui'
import type { SupplyOrderKind } from '../api/placedOrders'
import type { Supply } from '../api/supplies'
import styles from './Products.module.css'
import { SupplyOrderForm } from './SupplyOrderForm'

/** Order a product or ask its dealer (ATC-082). What is out of stock can only be asked about. */
export function OrderSupply({ product }: Readonly<{ product: Supply }>) {
  const { t } = useTranslation('supplyOrders')
  const navigate = useNavigate()
  const [kind, setKind] = useState<SupplyOrderKind>()
  const outOfStock = product.stockStatus === 'OUT'

  return (
    // The buttons are gone when the form is open, so the focus goes to the form
    <FocusBox shown={kind ?? 'choose'} className={styles.steps}>
      {kind ? (
        <SupplyOrderForm
          kind={kind}
          product={product}
          onSent={({ order }) =>
            void navigate(`/supplies/orders/${String(order?.id)}`, { state: { sent: true } })
          }
          onCancel={() => setKind(undefined)}
        />
      ) : (
        <Card title={t('choose.title')} className={styles.card}>
          <p className={styles.text}>{t(outOfStock ? 'choose.out' : 'choose.text')}</p>
          <div className={styles.buttons}>
            {!outOfStock && <Button onClick={() => setKind('ORDER')}>{t('choose.ORDER')}</Button>}
            <Button variant="secondary" onClick={() => setKind('ENQUIRY')}>
              {t('choose.ENQUIRY')}
            </Button>
          </div>
        </Card>
      )}
    </FocusBox>
  )
}
