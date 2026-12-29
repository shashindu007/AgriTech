import { zodResolver } from '@hookform/resolvers/zod'
import { useMemo } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, Input, Select } from '../../../components/ui'
import { formatReportDate, todayInSriLanka } from '../../../lib/format'
import { markRefusedFields } from '../../../lib/refusedFields'
import { useAddPrice, type NewPrice } from '../api/mutations'
import type { MarketPrice, PriceType } from '../api/queries'
import { PRICE_TYPES } from '../hooks/usePriceFilters'
import { priceEntrySchema, priceValue, type PriceEntryValues } from '../schemas/adminPriceSchemas'
import { errorText, type AdminPriceOptions } from './adminPriceOptions'
import styles from './AdminPriceForm.module.css'

const FIELDS = [
  'sourceCode',
  'reportDate',
  'crop',
  'variety',
  'market',
  'priceType',
  'unit',
  'priceMin',
  'priceMax',
  'priceAvg',
] as const satisfies readonly (keyof PriceEntryValues)[]

type FieldName = (typeof FIELDS)[number]

/** The server's field name, as the form names it. "prices" is about all three prices. */
function formField(field: string | undefined): FieldName {
  return field === 'prices' ? 'priceAvg' : (FIELDS.find((name) => name === field) ?? 'priceAvg')
}

type PriceEntryCardProps = {
  options: AdminPriceOptions
  listsUnavailable: boolean
  /** Opens the correction of a price that is already saved */
  onCorrect?: (saved: NewPrice) => void
}

/**
 * One reference price typed in by an admin (ATC-051), for a single price from a report. It
 * gets the same checks as a line in a price file. After a save, the report fields stay, so the
 * next price from the same report needs only the crop and prices.
 */
export function PriceEntryCard({
  options,
  listsUnavailable,
  onCorrect,
}: Readonly<PriceEntryCardProps>) {
  const { t, i18n } = useTranslation('prices')
  const today = todayInSriLanka()
  const schema = useMemo(() => priceEntrySchema(today), [today])
  const addPrice = useAddPrice()
  const {
    register,
    handleSubmit,
    setValue,
    setError,
    getFieldState,
    resetField,
    control,
    formState: { errors },
  } = useForm<PriceEntryValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      sourceCode: '',
      reportDate: today,
      crop: '',
      variety: '',
      market: '',
      priceType: '',
      unit: '',
      priceMin: '',
      priceMax: '',
      priceAvg: '',
    },
  })

  const crop = useWatch({ control, name: 'crop' })
  const varieties = options.crops.find((option) => option.value === crop)?.varieties ?? []

  const onSubmit = handleSubmit((values) => {
    const price: NewPrice = {
      sourceCode: values.sourceCode,
      reportDate: values.reportDate,
      crop: values.crop,
      variety: values.variety || null,
      market: values.market,
      priceType: values.priceType as PriceType,
      unit: values.unit,
      priceMin: priceValue(values.priceMin),
      priceMax: priceValue(values.priceMax),
      priceAvg: priceValue(values.priceAvg),
    }
    addPrice.mutate(price, {
      onSuccess: () => {
        resetField('priceMin')
        resetField('priceMax')
        resetField('priceAvg')
      },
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
    })
  })

  const field = (name: FieldName) => ({
    error: errorText(t, errors[name]?.message),
    ...register(name),
  })

  return (
    <Card title={t('admin.entry.title')} className={styles.card}>
      <p className={styles.intro}>{t('admin.entry.intro')}</p>
      <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
        <div className={`${styles.fields} ${styles.three}`}>
          <Select
            label={t('admin.field.source')}
            disabled={listsUnavailable}
            {...field('sourceCode')}
          >
            <option value="">{t('admin.field.choose')}</option>
            {options.sources.map((source) => (
              <option key={source.value} value={source.value}>
                {source.label}
              </option>
            ))}
          </Select>
          <Input
            type="date"
            label={t('admin.field.reportDate')}
            max={today}
            {...field('reportDate')}
          />
          <Select label={t('admin.field.market')} disabled={listsUnavailable} {...field('market')}>
            <option value="">{t('admin.field.choose')}</option>
            {options.markets.map((market) => (
              <option key={market.value} value={market.value}>
                {market.label}
              </option>
            ))}
          </Select>
          <Select
            label={t('admin.field.crop')}
            disabled={listsUnavailable}
            {...field('crop')}
            onChange={(event) => {
              // A variety belongs to one crop, so a new crop starts with no variety
              setValue('crop', event.target.value, { shouldValidate: true })
              setValue('variety', '')
            }}
          >
            <option value="">{t('admin.field.choose')}</option>
            {options.crops.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </Select>
          <Select
            label={t('admin.field.variety')}
            disabled={listsUnavailable || varieties.length === 0}
            {...field('variety')}
          >
            <option value="">{t('admin.field.noVariety')}</option>
            {varieties.map((variety) => (
              <option key={variety} value={variety}>
                {variety}
              </option>
            ))}
          </Select>
          <Select label={t('admin.field.priceType')} {...field('priceType')}>
            <option value="">{t('admin.field.choose')}</option>
            {PRICE_TYPES.map((type) => (
              <option key={type} value={type}>
                {t(`priceType.${type}`)}
              </option>
            ))}
          </Select>
          <Select label={t('admin.field.unit')} disabled={listsUnavailable} {...field('unit')}>
            <option value="">{t('admin.field.choose')}</option>
            {options.units.map((unit) => (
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
        </div>
        <Button
          type="submit"
          withIcon
          className={styles.submit}
          disabled={listsUnavailable || addPrice.isPending}
        >
          {addPrice.isPending ? t('admin.entry.sending') : t('admin.entry.submit')}
        </Button>
      </form>
      {addPrice.isSuccess && <Saved price={addPrice.data} language={i18n.language} />}
      {addPrice.isError && (
        <SaveError
          error={addPrice.error}
          onCorrect={
            onCorrect && addPrice.variables ? () => onCorrect(addPrice.variables) : undefined
          }
        />
      )}
    </Card>
  )
}

function Saved({ price, language }: Readonly<{ price: MarketPrice; language: string }>) {
  const { t } = useTranslation('prices')
  const crop = (language === 'si' && price.crop?.nameSi) || price.crop?.nameEn || ''
  return (
    <Alert tone="success" title={t('admin.entry.savedTitle')}>
      {t('admin.entry.saved', {
        crop,
        market: price.market?.name ?? '',
        date: price.reportDate ? formatReportDate(price.reportDate) : '',
      })}
    </Alert>
  )
}

/** Field problems are on the fields; the other failures get one message here. */
function SaveError({ error, onCorrect }: Readonly<{ error: Error; onCorrect?: () => void }>) {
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
  if (status === 409) {
    return (
      <Alert tone="warning" title={t('admin.entry.alreadyTitle')}>
        <p>{t('admin.entry.already')}</p>
        {onCorrect && (
          <Button variant="secondary" onClick={onCorrect}>
            {t('admin.correct.fromEntry')}
          </Button>
        )}
      </Alert>
    )
  }
  return (
    <Alert tone="error" title={t('admin.state.sendErrorTitle')}>
      {t('admin.state.sendErrorText')}
    </Alert>
  )
}
