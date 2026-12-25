import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card } from '../../../components/ui'
import { useCancelOrder } from '../api/mutations'
import type { Order } from '../api/queries'
import { CancelOrderForm } from './CancelOrderForm'
import styles from './ListingCard.module.css'
import { OrderNews } from './OrderNews'

/**
 * The farmer or the buyer cancels their order with a reason (ATC-074). The server decides whether it
 * is still possible (canCancel), and checks it again.
 */
export function CancelOrder({ order }: Readonly<{ order: Order }>) {
  const { t } = useTranslation('marketplace')
  // Here and not in the card: the message stays when the order is cancelled and the card is gone
  const save = useCancelOrder(order.id ?? 0)
  const [news, setNews] = useState<'cancelled' | 'changed'>()
  const [form, setForm] = useState<'open' | 'kept'>()

  const show = (happened: 'cancelled' | 'changed') => {
    setNews(happened)
    setForm(undefined)
  }

  const send = (reason: string, markRefused: () => void) => {
    setNews(undefined)
    save.mutate(
      { reason },
      {
        onSuccess: () => show('cancelled'),
        onError: (error) => {
          if (hasStatus(error, 409)) show('changed')
          else if (hasStatus(error, 400)) markRefused()
        },
      },
    )
  }

  return (
    <>
      {news && (
        <OrderNews
          text={t(news === 'cancelled' ? 'orders.cancel.done' : 'orders.news.changed')}
          saved={news === 'cancelled'}
        />
      )}
      {save.isError && !hasStatus(save.error, 409) && !hasStatus(save.error, 400) && (
        <Alert tone="error">{t('orders.cancel.saveFailed')}</Alert>
      )}
      {order.canCancel &&
        (form === 'open' ? (
          <Card title={t('orders.cancel.open')} className={styles.card}>
            <Alert tone="warning">{t('orders.cancel.warning')}</Alert>
            <CancelOrderForm
              saving={save.isPending}
              onSend={send}
              onKeep={() => {
                save.reset()
                setForm('kept')
              }}
            />
          </Card>
        ) : (
          <div className={styles.actions}>
            <Button
              variant="secondary"
              // After "Keep the order" a keyboard user goes on from here
              autoFocus={form === 'kept'}
              onClick={() => {
                setNews(undefined)
                setForm('open')
              }}
            >
              {t('orders.cancel.open')}
            </Button>
          </div>
        ))}
    </>
  )
}

/** 409: the other side was faster. 400: the form shows it at the reason. */
const hasStatus = (error: Error, status: number) =>
  error instanceof ApiError && error.status === status
