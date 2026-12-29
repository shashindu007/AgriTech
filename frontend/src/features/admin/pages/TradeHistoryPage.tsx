import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { useSearchParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, Input, PageHeader, Select } from '../../../components/ui'
import { isTradeKind, TRADE_KINDS, useTradeHistory, type TradeKind } from '../api/tradeQueries'
import styles from '../components/Trade.module.css'
import { TradeSummary } from '../components/TradeSummary'
import { TradeTimeline } from '../components/TradeTimeline'
import { isRecordNumber, tradeSearchSchema, type TradeSearch } from '../schemas/tradeSchema'

/**
 * What happened to one offer and the order it became (ATC-075), for example when a farmer and a
 * buyer do not agree. The number is kept in the page address, so a shared link shows the same sale.
 */
export function TradeHistoryPage() {
  const { t } = useTranslation('admin')
  const [params, setParams] = useSearchParams()
  const kindParam = params.get('kind')
  const kind = isTradeKind(kindParam) ? kindParam : 'orders'
  const id = params.get('id') ?? ''

  return (
    <div className={styles.page}>
      <PageHeader title={t('trades.title')} subtitle={t('trades.intro')} />
      {/* The form shows the number in the address again when it changes, for example with Back */}
      <TradeSearchForm
        key={params.toString()}
        search={{ kind, id }}
        onSearch={(next) => setParams(next)}
      />
      {isRecordNumber(id) && <Trade kind={kind} id={id} />}
    </div>
  )
}

function TradeSearchForm({
  search,
  onSearch,
}: Readonly<{ search: TradeSearch; onSearch: (search: TradeSearch) => void }>) {
  const { t } = useTranslation('admin')
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<TradeSearch>({ resolver: zodResolver(tradeSearchSchema), defaultValues: search })

  return (
    <Card title={t('trades.find')}>
      <form
        className={styles.search}
        noValidate
        onSubmit={(event) => void handleSubmit(onSearch)(event)}
      >
        <Select label={t('trades.kindLabel')} {...register('kind')}>
          {TRADE_KINDS.map((kind) => (
            <option key={kind} value={kind}>
              {t(`trades.kind.${kind}`)}
            </option>
          ))}
        </Select>
        <Input
          label={t('trades.number')}
          hint={t('trades.numberHint')}
          inputMode="numeric"
          error={errors.id && t('trades.error.number')}
          {...register('id')}
        />
        <Button type="submit">{t('trades.show')}</Button>
      </form>
    </Card>
  )
}

function Trade({ kind, id }: Readonly<{ kind: TradeKind; id: string }>) {
  const { t } = useTranslation('admin')
  const { data, isPending, error } = useTradeHistory(kind, id)

  if (isPending) return <p role="status">{t('trades.loading')}</p>
  if (error) {
    const status = error instanceof ApiError ? error.status : 0
    if (status === 401 || status === 403) {
      return (
        <Alert tone="error" title={t('trades.noAccessTitle')}>
          {t('auditLog.noAccessText')}
        </Alert>
      )
    }
    if (status === 404) {
      return (
        <Alert tone="warning" title={t(`trades.notFound.${kind}`, { id })}>
          {t('trades.notFoundText')}
        </Alert>
      )
    }
    return <Alert tone="error">{t('trades.loadError')}</Alert>
  }

  return (
    <>
      <TradeSummary trade={data} />
      <TradeTimeline trade={data} />
    </>
  )
}
