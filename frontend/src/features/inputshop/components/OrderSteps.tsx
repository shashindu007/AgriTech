import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { FocusBox } from '../../../components/layout/FocusBox'
import { Alert, Button, Card } from '../../../components/ui'
import {
  useChangeOrderStatus,
  type InputOrderStatus,
  type ReceivedOrderDetails,
} from '../api/receivedOrders'
import { CancelReasonForm } from './CancelReasonForm'
import styles from './Products.module.css'

/**
 * The next steps of an order (ATC-083). The server says which ones are possible (nextStatuses), and
 * checks it again, so these rules are not repeated here.
 */
export function OrderSteps({ order = {}, nextStatuses = [] }: Readonly<ReceivedOrderDetails>) {
  const { t } = useTranslation('dealerOrders')
  const { id = 0, status = 'NEW', kind = 'ORDER' } = order
  const save = useChangeOrderStatus(id)
  const [news, setNews] = useState<'saved' | 'changed'>()
  const [cancelling, setCancelling] = useState(false)

  const change = (next: InputOrderStatus, reason?: string, markRefused?: () => void) => {
    setNews(undefined)
    save.mutate(
      { seenStatus: status, status: next, reason },
      {
        onSuccess: () => finish('saved'),
        onError: (error) => {
          // Somebody else, for example on the shop's other phone, was faster
          if (hasStatus(error, 409)) finish('changed')
          else if (hasStatus(error, 400)) markRefused?.()
        },
      },
    )
  }
  const finish = (happened: 'saved' | 'changed') => {
    setNews(happened)
    setCancelling(false)
  }

  // A 400 is shown at the reason, when there is one
  const failed =
    save.isError && !hasStatus(save.error, 409) && !(cancelling && hasStatus(save.error, 400))
  // Nothing is collected after an enquiry: it is answered
  const textOf = (next: Step) => (kind === 'ENQUIRY' && next === 'COMPLETED' ? 'ANSWERED' : next)
  const steps = nextStatuses.filter(isStep)
  return (
    // The button of a step is gone after it, so the focus goes to the news
    <FocusBox shown={`${status} ${String(cancelling)}`} className={styles.steps}>
      {news === 'saved' && <Alert tone="success">{t('step.saved')}</Alert>}
      {news === 'changed' && <Alert>{t('step.changed')}</Alert>}
      {failed && <Alert tone="error">{t('step.failed')}</Alert>}
      {nextStatuses.length === 0 && <p className={styles.text}>{t(`closed.${kind}`)}</p>}
      {nextStatuses.length > 0 && (
        <Card title={t(cancelling ? 'cancel.title' : 'step.title')} className={styles.card}>
          {cancelling ? (
            <CancelReasonForm
              saving={save.isPending}
              onSend={(reason, markRefused) => change('CANCELLED', reason, markRefused)}
              onKeep={() => {
                save.reset()
                setCancelling(false)
              }}
            />
          ) : (
            <>
              {steps.map((next) => (
                <p key={next} className={styles.text}>
                  {t(`step.${textOf(next)}.hint`)}
                </p>
              ))}
              {/* New buttons for a new status, so the focus is never on the step after this one */}
              <div key={status} className={styles.buttons}>
                {steps.map((next) => (
                  <Button key={next} disabled={save.isPending} onClick={() => change(next)}>
                    {t(save.isPending ? 'step.saving' : `step.${textOf(next)}.do`)}
                  </Button>
                ))}
                {nextStatuses.includes('CANCELLED') && (
                  <Button
                    variant="secondary"
                    disabled={save.isPending}
                    onClick={() => {
                      save.reset()
                      setNews(undefined)
                      setCancelling(true)
                    }}
                  >
                    {t('cancel.open')}
                  </Button>
                )}
              </div>
            </>
          )}
        </Card>
      )}
    </FocusBox>
  )
}

/** Cancelling has its own form, and nothing goes back to received */
type Step = Exclude<InputOrderStatus, 'NEW' | 'CANCELLED'>

const isStep = (status: InputOrderStatus): status is Step =>
  status !== 'NEW' && status !== 'CANCELLED'

const hasStatus = (error: Error, status: number) =>
  error instanceof ApiError && error.status === status
