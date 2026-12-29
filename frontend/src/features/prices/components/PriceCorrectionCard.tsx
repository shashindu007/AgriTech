import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, Input, Select, Table, type TableColumn } from '../../../components/ui'
import { formatAmount, formatRupees, todayInSriLanka } from '../../../lib/format'
import { markRefusedFields } from '../../../lib/refusedFields'
import { useCorrectPrice } from '../api/mutations'
import { useReferencePrices, type MarketPrice, type PriceFilters } from '../api/queries'
import {
  priceCorrectionSchema,
  priceValue,
  type PriceCorrectionFormValues,
} from '../schemas/adminPriceSchemas'
import { errorText, localName, type AdminPriceOptions } from './adminPriceOptions'
import styles from './AdminPriceForm.module.css'

/** Where to look first, for example after "Already saved" in the one-price form. */
export type CorrectionTarget = { reportDate: string; cropId?: number; marketId?: number }

type PriceCorrectionCardProps = {
  options: AdminPriceOptions
  listsUnavailable: boolean
  target?: CorrectionTarget
}

/**
 * Correct a saved reference price (ATC-051), for example 3800 typed instead of 380. The admin
 * finds the price by report date (and crop or market), then changes the unit or the prices and
 * says why. The server keeps who, when, why, before and after for the audit history.
 */
export function PriceCorrectionCard({
  options,
  listsUnavailable,
  target,
}: Readonly<PriceCorrectionCardProps>) {
  const { t } = useTranslation('prices')
  const today = todayInSriLanka()
  const [reportDate, setReportDate] = useState(target?.reportDate ?? today)
  const [cropId, setCropId] = useState(target?.cropId)
  const [marketId, setMarketId] = useState(target?.marketId)
  const [selected, setSelected] = useState<MarketPrice | null>(null)
  const [corrected, setCorrected] = useState<MarketPrice | null>(null)

  const filters: PriceFilters = { from: reportDate, to: reportDate, cropId, marketId }
  const prices = useReferencePrices(0, filters, reportDate !== '')
  const items = prices.data?.items ?? []
  const total = prices.data?.totalItems ?? 0

  const names = useNames()
  const columns: TableColumn<MarketPrice>[] = [
    { header: t('admin.field.crop'), cell: (price) => names.crop(price) },
    { header: t('admin.field.market'), cell: (price) => price.market?.name },
    {
      header: t('admin.field.priceType'),
      cell: (price) => (price.priceType ? t(`priceType.${price.priceType}`) : ''),
    },
    { header: t('admin.correct.price'), cell: (price) => names.price(price), align: 'end' },
    {
      header: t('admin.correct.action'),
      cell: (price) => (
        <Button
          variant="secondary"
          aria-label={t('admin.correct.actionLabel', {
            crop: names.crop(price),
            market: price.market?.name ?? '',
          })}
          onClick={() => {
            setCorrected(null)
            setSelected(price)
          }}
        >
          {t('admin.correct.action')}
        </Button>
      ),
    },
  ]

  return (
    <Card title={t('admin.correct.title')} className={styles.card}>
      <p className={styles.intro}>{t('admin.correct.intro')}</p>
      <div className={`${styles.fields} ${styles.three}`}>
        <Input
          type="date"
          label={t('admin.field.reportDate')}
          max={today}
          value={reportDate}
          onChange={(event) => setReportDate(event.target.value)}
        />
        <Select
          label={t('admin.field.crop')}
          disabled={listsUnavailable}
          value={cropId ?? ''}
          onChange={(event) =>
            setCropId(event.target.value ? Number(event.target.value) : undefined)
          }
        >
          <option value="">{t('admin.correct.anyCrop')}</option>
          {options.crops.map((crop) => (
            <option key={crop.id} value={crop.id}>
              {crop.label}
            </option>
          ))}
        </Select>
        <Select
          label={t('admin.field.market')}
          disabled={listsUnavailable}
          value={marketId ?? ''}
          onChange={(event) =>
            setMarketId(event.target.value ? Number(event.target.value) : undefined)
          }
        >
          <option value="">{t('admin.correct.anyMarket')}</option>
          {options.markets.map((market) => (
            <option key={market.id} value={market.id}>
              {market.label}
            </option>
          ))}
        </Select>
      </div>

      {corrected && (
        <Alert tone="success" title={t('admin.correct.savedTitle')}>
          {t('admin.correct.saved', {
            crop: names.crop(corrected),
            market: corrected.market?.name ?? '',
          })}
        </Alert>
      )}

      {prices.isError && <Alert tone="error">{t('admin.correct.loadError')}</Alert>}
      {prices.isSuccess && items.length === 0 && <p>{t('admin.correct.none')}</p>}
      {items.length > 0 && (
        <>
          <p className={styles.tableTitle} aria-hidden="true">
            {t('admin.correct.listCaption')}
          </p>
          <Table
            caption={t('admin.correct.listCaption')}
            columns={columns}
            rows={items}
            rowKey={(price) => price.id ?? 0}
          />
          {total > items.length && <p>{t('admin.correct.more', { shown: items.length, total })}</p>}
        </>
      )}

      {selected && (
        <CorrectionForm
          // A new price starts a new form with its own saved values
          key={selected.id}
          price={selected}
          options={options}
          onDone={(price) => {
            setSelected(null)
            setCorrected(price)
          }}
          onCancel={() => setSelected(null)}
        />
      )}
    </Card>
  )
}

/** Names and prices of a saved price, in the screen's language. */
function useNames() {
  const { t, i18n } = useTranslation('prices')
  const crop = (price: MarketPrice) => {
    const name = (i18n.language === 'si' && price.crop?.nameSi) || price.crop?.nameEn || ''
    return price.varietyName ? `${name} (${price.varietyName})` : name
  }
  const price = (saved: MarketPrice) => {
    // The short unit text of the price list ("/kg"); a unit added later shows its code
    const code = saved.unit?.code ?? ''
    const unit = t(`unit.${code as 'KG'}`, { defaultValue: code })
    const { priceMinLkr: min, priceMaxLkr: max, priceAvgLkr: avg } = saved
    const parts: string[] = []
    if (avg !== null && avg !== undefined) {
      parts.push(formatRupees(avg))
    }
    if (min !== null && min !== undefined && max !== null && max !== undefined) {
      parts.push(t('row.range', { min: formatRupees(min), max: formatAmount(max) }))
    } else if (min !== null && min !== undefined) {
      parts.push(formatRupees(min))
    } else if (max !== null && max !== undefined) {
      parts.push(formatRupees(max))
    }
    return `${parts.join(' · ')} /${unit}`
  }
  return { crop, price }
}

const amountText = (amount: number | null | undefined) =>
  amount === null || amount === undefined ? '' : String(amount)

type CorrectionFormProps = {
  price: MarketPrice
  options: AdminPriceOptions
  onDone: (price: MarketPrice) => void
  onCancel: () => void
}

const FORM_FIELDS = ['unit', 'priceMin', 'priceMax', 'priceAvg', 'reason'] as const

/** The server's field name, as the form names it. "prices" is about all three prices. */
function formField(field: string | undefined): (typeof FORM_FIELDS)[number] {
  return FORM_FIELDS.find((name) => name === field) ?? 'priceAvg'
}

function CorrectionForm({ price, options, onDone, onCancel }: Readonly<CorrectionFormProps>) {
  const { t, i18n } = useTranslation('prices')
  const names = useNames()
  const correct = useCorrectPrice()
  const saved: PriceCorrectionFormValues = {
    unit: price.unit?.code ?? '',
    priceMin: amountText(price.priceMinLkr),
    priceMax: amountText(price.priceMaxLkr),
    priceAvg: amountText(price.priceAvgLkr),
    reason: '',
  }
  const {
    register,
    handleSubmit,
    setError,
    getFieldState,
    formState: { errors },
  } = useForm<PriceCorrectionFormValues>({
    resolver: zodResolver(priceCorrectionSchema()),
    defaultValues: saved,
  })

  // A deactivated unit is not in the list (ATC-098), but a price that has it can keep it
  const units =
    saved.unit === '' || options.units.some((unit) => unit.value === saved.unit)
      ? options.units
      : [
          ...options.units,
          {
            value: saved.unit,
            label: localName(i18n.language, price.unit?.nameEn, price.unit?.nameSi) || saved.unit,
          },
        ]

  const onSubmit = handleSubmit((values) => {
    const unchanged =
      values.unit === saved.unit &&
      priceValue(values.priceMin) === priceValue(saved.priceMin) &&
      priceValue(values.priceMax) === priceValue(saved.priceMax) &&
      priceValue(values.priceAvg) === priceValue(saved.priceAvg)
    if (unchanged) {
      markRefusedFields({ setError, getFieldState }, ['priceAvg'], 'nothingChanged')
      return
    }
    correct.mutate(
      {
        id: price.id ?? 0,
        unit: values.unit,
        priceMin: priceValue(values.priceMin),
        priceMax: priceValue(values.priceMax),
        priceAvg: priceValue(values.priceAvg),
        reason: values.reason.trim(),
      },
      {
        onSuccess: onDone,
        onError: (error) => {
          // A field the server did not accept is marked on the field itself
          if (error instanceof ApiError && error.code === 'VALIDATION_FAILED') {
            const body = error.body as { errors?: { field?: string }[] } | null
            markRefusedFields(
              { setError, getFieldState },
              (body?.errors ?? []).map((invalid) => formField(invalid.field)),
              'serverInvalid',
            )
          }
        },
      },
    )
  })

  const field = (name: (typeof FORM_FIELDS)[number]) => ({
    error: errorText(t, errors[name]?.message),
    ...register(name),
  })

  return (
    <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
      <p className={styles.tableTitle}>
        {t('admin.correct.editing', {
          crop: names.crop(price),
          market: price.market?.name ?? '',
          type: price.priceType ? t(`priceType.${price.priceType}`) : '',
        })}
      </p>
      <div className={`${styles.fields} ${styles.three}`}>
        <Select label={t('admin.field.unit')} {...field('unit')}>
          <option value="">{t('admin.field.choose')}</option>
          {units.map((unit) => (
            <option key={unit.value} value={unit.value}>
              {unit.label}
            </option>
          ))}
        </Select>
        <Input
          inputMode="decimal"
          autoComplete="off"
          label={t('admin.field.priceMin')}
          {...field('priceMin')}
        />
        <Input
          inputMode="decimal"
          autoComplete="off"
          label={t('admin.field.priceMax')}
          {...field('priceMax')}
        />
        <Input
          inputMode="decimal"
          autoComplete="off"
          label={t('admin.field.priceAvg')}
          hint={t('admin.field.pricesHint')}
          {...field('priceAvg')}
        />
        <div className={styles.wide}>
          <Input
            label={t('admin.correct.reason')}
            hint={t('admin.correct.reasonHint')}
            autoComplete="off"
            {...field('reason')}
          />
        </div>
      </div>
      <div className={styles.buttons}>
        <Button type="submit" withIcon disabled={correct.isPending}>
          {correct.isPending ? t('admin.correct.sending') : t('admin.correct.submit')}
        </Button>
        <Button variant="secondary" onClick={onCancel}>
          {t('admin.correct.cancel')}
        </Button>
      </div>
      {correct.isError && <CorrectError error={correct.error} />}
    </form>
  )
}

/** Field problems are on the fields; the other failures get one message here. */
function CorrectError({ error }: Readonly<{ error: Error }>) {
  const { t } = useTranslation('prices')
  const status = error instanceof ApiError ? error.status : 0
  if (status === 400) {
    return null
  }
  if (status === 401 || status === 403) {
    return (
      <Alert tone="error" title={t('admin.state.noAccessTitle')}>
        {t('admin.state.noAccessText')}
      </Alert>
    )
  }
  if (status === 404) {
    return (
      <Alert tone="error" title={t('admin.correct.goneTitle')}>
        {t('admin.correct.gone')}
      </Alert>
    )
  }
  return (
    <Alert tone="error" title={t('admin.state.sendErrorTitle')}>
      {t('admin.state.sendErrorText')}
    </Alert>
  )
}
