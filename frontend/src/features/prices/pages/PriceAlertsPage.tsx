import { useEffect, useRef, useState, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { LazyPart } from '../../../components/status/LazyPart'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button, Card, EmptyState, PageHeader } from '../../../components/ui'
import { readId } from '../../../lib/addressValues'
import { isNoAccess } from '../../../lib/queryProblems'
import { usePriceAlertAction, type PriceAlertAction } from '../api/alertMutations'
import { usePriceAlerts, type PriceAlert } from '../api/alertQueries'
import { problemKey, type PriceAlertProblem } from '../components/priceAlertProblem'
import { PriceAlertRow } from '../components/PriceAlertRow'
import { readPriceFilters } from '../hooks/usePriceFilters'
import styles from './PriceAlertsPage.module.css'

/** What the farmer does now, or what happened last. Every step starts with a new one. */
type Step = {
  /** The open form: a new alert, or another target for this one */
  form?: 'new' | PriceAlert
  /** The form that was closed without saving */
  closed?: 'new' | number
  news?: 'created' | 'changed' | PriceAlertAction['action']
  problem?: PriceAlertProblem
}

const START: Step = {}

/**
 * My price alerts (ATC-052): the ones that wait for a report, then the ones that were reached. The
 * server shows each farmer only their own. A notification opens this page with ?alert=17 to point
 * at one. The link on the prices page brings its filters, and a new alert starts with them.
 */
export function PriceAlertsPage() {
  const { t } = useTranslation('priceAlerts')
  const alerts = usePriceAlerts()
  const act = usePriceAlertAction()
  const [params] = useSearchParams()
  const wanted = readId(params.get('alert'))
  const [step, setStep] = useState(START)
  const { form, closed, news, problem } = step

  const noAccess = isNoAccess(alerts.error)
  const list = alerts.data ?? []
  const waiting = list.filter((alert) => alert.active)
  const reached = list.filter((alert) => !alert.active)

  const run = (id: number, action: PriceAlertAction['action']) => {
    setStep({})
    act.mutate(
      { id, action },
      {
        onSuccess: () => setStep({ news: action }),
        onError: (error) => setStep({ problem: problemKey(error) }),
      },
    )
  }

  const addButton = (
    <Button withIcon autoFocus={closed === 'new'} onClick={() => setStep({ form: 'new' })}>
      {t('page.add')}
    </Button>
  )

  /** The form is above the lists: an alert can move from one to the other while the farmer types. */
  const formCard = (open: 'new' | PriceAlert) => {
    const saved = open === 'new' ? undefined : open
    const handlers = {
      onSaved: () => setStep({ news: saved ? 'changed' : 'created' }),
      onCancel: () => setStep({ closed: saved?.id ?? 'new' }),
    }
    return (
      <TakesFocus key={saved?.id ?? 'new'}>
        <Card title={saved ? t('form.changeTitle') : t('form.newTitle')}>
          <LazyPart name="price alert form" download={() => import('../components/PriceAlertForm')}>
            {({ NewPriceAlertForm, ChangePriceAlertForm }) =>
              saved ? (
                <ChangePriceAlertForm alert={saved} {...handlers} />
              ) : (
                <NewPriceAlertForm start={readPriceFilters(params)} {...handlers} />
              )
            }
          </LazyPart>
        </Card>
      </TakesFocus>
    )
  }

  const group = (title: string, rows: readonly PriceAlert[]) =>
    rows.length > 0 && (
      <Card title={title}>
        <ul className={styles.list}>
          {rows.map((alert) => (
            <PriceAlertRow
              key={alert.id}
              alert={alert}
              pointedAt={alert.id === wanted}
              formClosed={alert.id === closed}
              pending={act.isPending}
              onAction={(action) => run(alert.id ?? 0, action)}
              onChange={() => setStep({ form: alert })}
            />
          ))}
        </ul>
      </Card>
    )

  const content = () => {
    if (noAccess) {
      return (
        <Alert tone="error" title={t('page.noAccessTitle')}>
          {t('page.noAccessText')}
        </Alert>
      )
    }
    if (!alerts.data) {
      return alerts.error ? (
        <Alert tone="error" title={t('page.loadErrorTitle')}>
          <p>{t('page.loadErrorText')}</p>
          <Button variant="secondary" onClick={() => void alerts.refetch()}>
            {t('page.retry')}
          </Button>
        </Alert>
      ) : (
        <p role="status">{t('page.loading')}</p>
      )
    }
    // The alert that is being changed is in the form
    const others = (rows: PriceAlert[]) =>
      typeof form === 'object' ? rows.filter(({ id }) => id !== form.id) : rows
    return (
      <>
        <OldDataNotice queries={[alerts]} />
        {wanted !== undefined && step === START && !list.some(({ id }) => id === wanted) && (
          <Alert>{t('page.gone')}</Alert>
        )}
        {news && (
          <TakesFocus>
            <Alert tone="success" title={t(`notice.${news}.title`)}>
              {news !== 'remove' && t(`notice.${news}.text`)}
            </Alert>
          </TakesFocus>
        )}
        {problem && (
          <TakesFocus>
            <Alert tone="error">{t(`problem.${problem}`)}</Alert>
          </TakesFocus>
        )}
        {form && formCard(form)}
        {list.length === 0 && !form && (
          <EmptyState title={t('page.emptyTitle')} text={t('page.emptyText')} action={addButton} />
        )}
        {group(t('group.waiting'), others(waiting))}
        {group(t('group.reached'), others(reached))}
      </>
    )
  }

  return (
    <div className={styles.page}>
      <Link to="/prices" className={styles.link}>
        {t('page.back')}
      </Link>
      <PageHeader
        title={t('page.title')}
        subtitle={t('page.intro')}
        actions={list.length > 0 && !noAccess && form !== 'new' ? addButton : undefined}
      />
      {content()}
    </div>
  )
}

/**
 * The button that was used is gone, so what comes instead takes the focus: a screen reader reads
 * it, and the browser scrolls to it.
 */
function TakesFocus({ children }: Readonly<{ children: ReactNode }>) {
  const box = useRef<HTMLDivElement>(null)
  useEffect(() => box.current?.focus(), [])
  return (
    <div ref={box} tabIndex={-1} className={styles.box}>
      {children}
    </div>
  )
}
