import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import {
  CropSelect,
  UnitSelect,
  useActiveCrops,
  useActiveUnits,
  type Unit,
} from '../../../components/form'
import { Alert, Button, Input, Select } from '../../../components/ui'
import { markRefusedFields } from '../../../lib/refusedFields'
import { useSavePriceAlert } from '../api/alertMutations'
import type { PriceAlert } from '../api/alertQueries'
import {
  usePriceFilterOptions,
  useReferencePrices,
  type PriceFilterOptions,
  type PriceFilters,
  type PriceType,
} from '../api/queries'
import { PRICE_TYPES } from '../hooks/usePriceFilters'
import {
  DIRECTIONS,
  newPriceAlert,
  priceAlertSchema,
  valuesOf,
  type PriceAlertErrorKey,
  type PriceAlertValues,
} from '../schemas/priceAlertSchema'
import { AlertAbout } from './AlertAbout'
import { latestPrice, reaches } from './comparePrices'
import { LatestPrice } from './LatestPrice'
import { problemKey } from './priceAlertProblem'
import styles from './PriceAlertForm.module.css'
import { unitLabel } from './unitLabel'

const FIELDS = [
  'cropId',
  'priceType',
  'marketId',
  'unitId',
  'direction',
  'price',
] as const satisfies readonly (keyof PriceAlertValues)[]

/** The kinds of units that a price can be for: never an area */
const PRICE_UNITS = ['WEIGHT', 'VOLUME', 'COUNT'] as const

type CloseHandlers = {
  onSaved: () => void
  onCancel: () => void
}

/** A new price alert (ATC-052). It waits for the lists, so the form can start with a choice. */
export function NewPriceAlertForm({ start, ...handlers }: CloseHandlers & { start: PriceFilters }) {
  const { t } = useTranslation('priceAlerts')
  const crops = useActiveCrops()
  const units = useActiveUnits()
  const options = usePriceFilterOptions()
  const lists = [crops, units, options]

  if (crops.data && units.data && options.data) {
    const markets = options.data.markets ?? []
    return (
      <PriceAlertForm
        start={newPriceAlert(start, { crops: crops.data, markets, units: units.data })}
        markets={markets}
        units={units.data}
        {...handlers}
      />
    )
  }
  if (lists.some((list) => list.isError || list.isPaused)) {
    return (
      <>
        <Alert tone="error">{t('form.listsError')}</Alert>
        <div className={styles.buttons}>
          <Button
            variant="secondary"
            onClick={() =>
              lists.filter((list) => !list.data).forEach((list) => void list.refetch())
            }
          >
            {t('page.retry')}
          </Button>
          <Button variant="secondary" onClick={handlers.onCancel}>
            {t('form.cancel')}
          </Button>
        </div>
      </>
    )
  }
  return <p role="status">{t('page.loading')}</p>
}

/** Another target for a saved price alert. Another crop, market or unit is a new alert. */
export function ChangePriceAlertForm({
  alert,
  ...handlers
}: CloseHandlers & { alert: PriceAlert }) {
  return <PriceAlertForm alert={alert} start={valuesOf(alert)} {...handlers} />
}

type PriceAlertFormProps = CloseHandlers & {
  alert?: PriceAlert
  start: PriceAlertValues
  markets?: NonNullable<PriceFilterOptions['markets']>
  units?: readonly Unit[]
}

function PriceAlertForm({
  alert,
  start,
  markets = [],
  units = [],
  onSaved,
  onCancel,
}: Readonly<PriceAlertFormProps>) {
  const { t, i18n } = useTranslation('priceAlerts')
  const { t: pricesT } = useTranslation('prices')
  const save = useSavePriceAlert(alert?.id)
  const {
    control,
    register,
    handleSubmit,
    setError,
    getFieldState,
    formState: { errors },
  } = useForm<PriceAlertValues>({
    resolver: zodResolver(priceAlertSchema(alert !== undefined)),
    defaultValues: start,
  })
  const [cropId, priceType, marketId, unitId, direction, price] = useWatch({
    control,
    name: FIELDS,
  })

  const unit = alert ? alert.unit : units.find(({ id }) => String(id) === unitId)
  const chosen = {
    cropId: Number(cropId) || undefined,
    marketId: Number(marketId) || undefined,
    priceType: (priceType || undefined) as PriceType | undefined,
  }
  const canCompare = Boolean(chosen.cropId && chosen.priceType && unit)
  const prices = useReferencePrices(0, chosen, canCompare)
  const latest =
    canCompare && !prices.isPlaceholderData
      ? latestPrice(prices.data?.items ?? [], unit?.code, direction)
      : undefined
  const alreadyReached =
    latest && Number(price) > 0 && reaches(latest.amount, direction, Number(price))

  const field = (name: keyof PriceAlertValues) => {
    const key = errors[name]?.message as PriceAlertErrorKey | undefined
    return { error: key && t(`errors.${key}`), ...register(name) }
  }

  const onSubmit = handleSubmit((values) =>
    save.mutate(values, {
      onSuccess: onSaved,
      onError: (error) => {
        if (!(error instanceof ApiError) || error.code !== 'VALIDATION_FAILED') return
        const body = error.body as { errors?: { field?: string }[] } | null
        markRefusedFields(
          { setError, getFieldState },
          // The server calls the price targetPriceLkr
          (body?.errors ?? []).map(
            (refused) => FIELDS.find((name) => name === refused.field) ?? 'price',
          ),
          'notAccepted' satisfies PriceAlertErrorKey,
        )
      },
    }),
  )

  return (
    <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
      {alert ? (
        <AlertAbout alert={alert} />
      ) : (
        <div className={styles.fields}>
          <CropSelect label={pricesT('filters.crop')} {...field('cropId')} />
          <Select label={pricesT('filters.priceType')} {...field('priceType')}>
            <option value="">{t('select.choose', { ns: 'common' })}</option>
            {PRICE_TYPES.map((type) => (
              <option key={type} value={type}>
                {pricesT(`priceType.${type}`)}
              </option>
            ))}
          </Select>
          <Select label={pricesT('filters.market')} {...field('marketId')}>
            <option value="">{t('form.anyMarket')}</option>
            {markets.map((market) => (
              <option key={market.id} value={market.id}>
                {market.name}
              </option>
            ))}
          </Select>
          <UnitSelect label={t('form.unit')} kind={PRICE_UNITS} {...field('unitId')} />
        </div>
      )}
      {canCompare && <LatestPrice prices={prices} latest={latest} unitCode={unit?.code} />}
      <div className={styles.fields}>
        <Select label={t('form.direction')} {...field('direction')}>
          {DIRECTIONS.map((choice) => (
            <option key={choice} value={choice}>
              {t(`form.${choice}`)}
            </option>
          ))}
        </Select>
        <Input
          inputMode="decimal"
          autoComplete="off"
          label={t('form.price')}
          hint={unit && t('form.priceHint', { unit: unitLabel(unit, pricesT, i18n.language) })}
          {...field('price')}
        />
      </div>
      {alreadyReached && <Alert>{t('latest.reached')}</Alert>}
      {save.isError && <Alert tone="error">{t(`problem.${problemKey(save.error)}`)}</Alert>}
      <div className={styles.buttons}>
        <Button type="submit" withIcon disabled={save.isPending}>
          {save.isPending ? t('form.saving') : t('form.save')}
        </Button>
        <Button variant="secondary" onClick={onCancel} disabled={save.isPending}>
          {t('form.cancel')}
        </Button>
      </div>
    </form>
  )
}
