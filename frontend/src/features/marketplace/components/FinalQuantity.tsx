import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, Tile } from '../../../components/ui'
import { formatRupees } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import { useAgreeOnQuantity } from '../api/mutations'
import type { Order } from '../api/queries'
import { FinalQuantityForm } from './FinalQuantityForm'
import styles from './ListingCard.module.css'
import { OrderNews } from './OrderNews'

type News = 'suggested' | 'completed' | 'sameAsTheirs' | 'changed'

/**
 * The last step of a sale (ATC-071): one side enters how much was really handed over, and the other
 * side confirms it or enters another quantity. The server decides who can do what
 * (canSuggestQuantity, canComplete), and checks it again.
 */
export function FinalQuantity({ order }: Readonly<{ order: Order }>) {
  const { t, i18n } = useTranslation('marketplace')
  // Here and not in the card: the message stays when the order is completed and the card is gone
  const save = useAgreeOnQuantity(order.id ?? 0)
  const [news, setNews] = useState<News>()
  const [form, setForm] = useState<'open' | 'cancelled'>()
  const { finalQuantity, canComplete = false } = order
  const entered = finalQuantity != null
  // Not true any more after the order is cancelled (ATC-074)
  const saved = news === 'suggested' || news === 'completed'

  const show = (happened: News) => {
    setNews(happened)
    setForm(undefined)
  }

  const send = (step: 'suggest' | 'confirm', quantity: number, markRefused?: () => void) => {
    setNews(undefined)
    save.mutate(
      { step, finalQuantity: quantity },
      {
        onSuccess: ({ order: now }) => {
          if (step === 'confirm') show('completed')
          // The other side entered the same quantity before, so it is my turn to confirm
          else show(now?.canComplete ? 'sameAsTheirs' : 'suggested')
        },
        onError: (error) => {
          if (isChanged(error)) show('changed')
          else if (isRefusedQuantity(error)) markRefused?.()
        },
      },
    )
  }

  return (
    <>
      {news && !(saved && order.status === 'CANCELLED') && (
        <OrderNews
          text={t(news === 'changed' ? 'orders.news.changed' : `orders.final.news.${news}`)}
          saved={saved}
        />
      )}
      {save.isError && !isChanged(save.error) && !isRefusedQuantity(save.error) && (
        <Alert tone="error">{t('orders.final.saveFailed')}</Alert>
      )}
      {order.canSuggestQuantity && (
        <Card title={t('orders.final.title')} className={styles.card}>
          {entered && form !== 'open' ? comparison(finalQuantity) : quantityForm()}
        </Card>
      )}
    </>
  )

  function quantityForm() {
    return (
      <>
        <p className={styles.details}>{t('orders.final.intro')}</p>
        <FinalQuantityForm
          order={order}
          saving={save.isPending}
          onSend={(quantity, markRefused) => send('suggest', quantity, markRefused)}
          onCancel={
            entered
              ? () => {
                  save.reset()
                  setForm('cancelled')
                }
              : undefined
          }
        />
      </>
    )
  }

  function comparison(final: number) {
    const unit = nameIn(order.unit, i18n.language)
    const facts = [
      {
        label: t('orders.final.agreed'),
        value: `${formatQuantity(order.quantity ?? 0)} ${unit}`,
      },
      { label: t('orders.final.title'), value: `${formatQuantity(final)} ${unit}` },
      { label: t('orders.final.total'), value: formatRupees(order.finalTotal ?? 0) },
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
        {canComplete && <Alert tone="warning">{t('orders.final.confirmText')}</Alert>}
        <div className={styles.actions}>
          {canComplete && (
            <Button onClick={() => send('confirm', final)} disabled={save.isPending}>
              {t(save.isPending ? 'answer.saving' : 'orders.final.confirm')}
            </Button>
          )}
          <Button
            variant="secondary"
            disabled={save.isPending}
            // After "Cancel" a keyboard user goes on from here
            autoFocus={form === 'cancelled'}
            onClick={() => {
              setNews(undefined)
              setForm('open')
            }}
          >
            {t(canComplete ? 'orders.final.another' : 'orders.final.change')}
          </Button>
        </div>
      </>
    )
  }
}

/**
 * The other side was faster, so trying the same again cannot help. A 403 means that the quantity is
 * my own now, for example entered on another phone.
 */
const isChanged = (error: Error) =>
  error instanceof ApiError && (error.status === 409 || error.status === 403)

/** The form shows this at the quantity */
const isRefusedQuantity = (error: Error) => error instanceof ApiError && error.status === 400
