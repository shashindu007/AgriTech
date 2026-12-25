import { useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { useAgreeOnDate } from '../api/mutations'
import type { Order } from '../api/queries'
import { useDateIsOver } from '../hooks/useDateIsOver'
import { CollectionDateForm } from './CollectionDateForm'
import styles from './ListingCard.module.css'
import offerStyles from './OfferForm.module.css'

/** What happened to the step: it was saved, or the server refused it */
type News = { happened: 'suggested' | 'confirmed' | 'changed' | 'dateOver' }

/**
 * What the farmer or the buyer can do with their order now (ATC-070): suggest a collection date, or
 * confirm it. The server decides who can do what (canSuggestDate, canConfirmDate), and checks it again.
 */
export function OrderActions({ order }: Readonly<{ order: Order }>) {
  const { t } = useTranslation('marketplace')
  const save = useAgreeOnDate(order.id ?? 0)
  const [news, setNews] = useState<News>()
  const [form, setForm] = useState<'open' | 'cancelled'>()
  const { collectionDate } = order
  const dateIsOver = useDateIsOver(collectionDate)

  const send = (step: 'suggest' | 'confirm', date: string, markRefused?: () => void) => {
    setNews(undefined)
    save.mutate(
      { step, collectionDate: date },
      {
        onSuccess: () => {
          setNews({ happened: step === 'suggest' ? 'suggested' : 'confirmed' })
          setForm(undefined)
        },
        onError: (error) => {
          const refused = refusal(error, step)
          if (refused) {
            setNews({ happened: refused })
            setForm(undefined)
          } else if (isRefusedDate(error)) markRefused?.()
        },
      },
    )
  }

  return (
    <>
      {news && <NewsMessage news={news} />}
      {save.isError && !refusal(save.error, save.variables.step) && !isRefusedDate(save.error) && (
        <Alert tone="error">{t('orders.saveFailed')}</Alert>
      )}
      {order.canSuggestDate && (
        <Card
          title={t(collectionDate ? 'orders.changeTitle' : 'orders.suggestTitle')}
          className={styles.card}
        >
          {suggestDate()}
        </Card>
      )}
      {order.canConfirmDate && collectionDate && !dateIsOver && (
        <Card title={t('orders.confirmTitle')} className={styles.card}>
          <p className={styles.details}>
            {t('orders.confirmText', { date: formatReportDate(collectionDate) })}
          </p>
          <div className={styles.actions}>
            <Button onClick={() => send('confirm', collectionDate)} disabled={save.isPending}>
              {t(save.isPending ? 'answer.saving' : 'orders.confirm')}
            </Button>
          </div>
        </Card>
      )}
    </>
  )

  function suggestDate() {
    if (collectionDate && form !== 'open') {
      return (
        <div className={styles.actions}>
          <Button
            variant="secondary"
            // After "Cancel" a keyboard user goes on from here
            autoFocus={form === 'cancelled'}
            onClick={() => {
              setNews(undefined)
              setForm('open')
            }}
          >
            {t('orders.change')}
          </Button>
        </div>
      )
    }
    return (
      <CollectionDateForm
        current={collectionDate}
        saving={save.isPending}
        onSend={(date, markRefused) => send('suggest', date, markRefused)}
        onCancel={
          collectionDate
            ? () => {
                save.reset()
                setForm('cancelled')
              }
            : undefined
        }
      />
    )
  }
}

function NewsMessage({ news }: Readonly<{ news: News }>) {
  const { t } = useTranslation('marketplace')
  const box = useRef<HTMLDivElement>(null)
  // The button with the focus is gone, so the message takes it, and a screen reader reads it
  useEffect(() => box.current?.focus(), [news])
  const saved = news.happened === 'suggested' || news.happened === 'confirmed'
  return (
    <div ref={box} className={offerStyles.news} tabIndex={-1}>
      <Alert tone={saved ? 'success' : 'warning'}>{t(`orders.news.${news.happened}`)}</Alert>
    </div>
  )
}

/** Why the server refused the step, when trying the same again cannot help */
function refusal(error: Error, step: 'suggest' | 'confirm'): 'changed' | 'dateOver' | undefined {
  if (!(error instanceof ApiError)) return undefined
  if (error.code === 'ORDER_CHANGED') return 'changed'
  // Only the buyer's confirmation is refused because the date is over
  return step === 'confirm' && error.code === 'CONFLICT' ? 'dateOver' : undefined
}

/** The form shows this at the date */
const isRefusedDate = (error: Error) => error instanceof ApiError && error.status === 400
