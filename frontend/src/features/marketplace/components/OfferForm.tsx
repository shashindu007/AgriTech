import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useId } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { PriceKindLabel } from '../../../components/price/PriceKindLabel'
import { Alert, Button, Input, Textarea, Tile } from '../../../components/ui'
import { daysAfter, formatRupees, todayInSriLanka } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import { useSubmitOffer, type Offer } from '../api/mutations'
import { useReloadListings, type FoundListing } from '../api/queries'
import {
  OFFER_MAX_DAYS,
  OFFER_NOTES_MAX,
  offerSchema,
  offerTotal,
  type OfferErrorKey,
  type OfferValues,
} from '../schemas/offerSchemas'
import formStyles from './ListingForm.module.css'
import { MarketplaceTermsNotice } from './MarketplaceTermsNotice'
import styles from './OfferForm.module.css'

type OfferFormProps = {
  listing: FoundListing
  onSent: (offer: Offer) => void
  onCancel: () => void
}

/**
 * A buyer's offer on a listing: price, quantity, last day and notes (ATC-063). The buyer sees the
 * total and the marketplace terms before sending. The server calculates the total again.
 */
export function OfferForm({ listing, onSent, onCancel }: Readonly<OfferFormProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const agreeErrorId = useId()
  const today = todayInSriLanka()
  const unit = nameIn(listing.unit, i18n.language)
  const available = listing.quantityAvailable ?? 0
  const minimum = listing.minOrderQuantity
  const withUnit = (amount: number) => `${formatQuantity(amount)} ${unit}`

  const submit = useSubmitOffer(listing.id ?? 0)
  const reloadListings = useReloadListings()
  const {
    control,
    register,
    handleSubmit,
    setError,
    trigger,
    formState: { errors, isSubmitted },
  } = useForm<OfferValues>({
    resolver: zodResolver(
      offerSchema({ today, available, minimum, counted: listing.unitKind === 'COUNT' }),
    ),
    defaultValues: { pricePerUnit: '', quantity: '', lastDay: '', notes: '', agree: false },
  })
  const [price, quantity] = useWatch({ control, name: ['pricePerUnit', 'quantity'] })
  const total = offerTotal(price, quantity)

  // The farmer may change the listing while the form is open. After a try, check the quantity again.
  useEffect(() => {
    if (isSubmitted) void trigger('quantity')
  }, [isSubmitted, available, minimum, trigger])

  const errorOf = (name: keyof OfferValues) => {
    const key = errors[name]?.message as OfferErrorKey | undefined
    return key
      ? t(`offer.error.${key}`, {
          available: withUnit(available),
          minimum: withUnit(minimum ?? 0),
          days: OFFER_MAX_DAYS,
          max: OFFER_NOTES_MAX,
        })
      : undefined
  }
  const field = (name: keyof OfferValues) => ({ error: errorOf(name), ...register(name) })
  const agreeError = errorOf('agree')

  const problemKey = () => {
    const { status = 0, code } = submit.error instanceof ApiError ? submit.error : {}
    if (status === 400) return 'checkFields'
    if (status === 401 || status === 403) return 'noAccess'
    if (status === 404) return 'notForSale'
    if (code === 'OFFER_EXISTS') return 'exists'
    if (code === 'OWN_LISTING') return 'ownListing'
    return status === 409 ? 'notEnough' : 'sendFailed'
  }

  /** Marks the fields the server refused. When our own rule finds the mistake, its message says more. */
  const markRefused = async (error: Error) => {
    for (const name of refusedFields(error)) {
      if (await trigger(name)) setError(name, { message: 'notAccepted' satisfies OfferErrorKey })
    }
  }

  const close = () => {
    if (submit.error instanceof ApiError && submit.error.status === 404) void reloadListings()
    onCancel()
  }

  const onSubmit = handleSubmit((values) =>
    submit.mutate(
      {
        pricePerUnit: Number(values.pricePerUnit),
        quantity: Number(values.quantity),
        lastDay: values.lastDay,
        notes: values.notes || null,
      },
      { onSuccess: onSent, onError: (error) => void markRefused(error) },
    ),
  )

  return (
    <form className={formStyles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
      <h4 className={styles.title}>{t('offer.formTitle')}</h4>
      <div className={formStyles.fields}>
        <Input
          autoFocus
          inputMode="decimal"
          autoComplete="off"
          label={t('offer.price', { unit })}
          {...field('pricePerUnit')}
        />
        <Input
          inputMode="decimal"
          autoComplete="off"
          label={t('offer.quantity', { unit })}
          hint={[
            t('offer.available', { amount: withUnit(available) }),
            minimum != null && t('offer.minimum', { amount: withUnit(minimum) }),
          ]
            .filter(Boolean)
            .join(' ')}
          {...field('quantity')}
        />
        <Input
          type="date"
          min={today}
          max={daysAfter(today, OFFER_MAX_DAYS)}
          label={t('offer.lastDay')}
          hint={t('offer.lastDayHint')}
          {...field('lastDay')}
        />
      </div>
      <Textarea rows={3} label={t('offer.notes')} hint={t('offer.notesHint')} {...field('notes')} />
      <Tile className={styles.total}>
        <PriceKindLabel kind="offer" />
        {total === null ? (
          <p>{t('offer.noTotal')}</p>
        ) : (
          <p>
            {t('offer.total')}: <span className={styles.amount}>{formatRupees(total)}</span>
          </p>
        )}
      </Tile>
      <MarketplaceTermsNotice />
      <div>
        <label className={styles.check}>
          <input
            type="checkbox"
            aria-invalid={agreeError ? true : undefined}
            aria-describedby={agreeError ? agreeErrorId : undefined}
            {...register('agree')}
          />
          {t('offer.agree')}
        </label>
        {agreeError && (
          <p id={agreeErrorId} className={styles.error}>
            {agreeError}
          </p>
        )}
      </div>
      {submit.isError && <Alert tone="error">{t(`offer.problem.${problemKey()}`)}</Alert>}
      <div className={formStyles.buttons}>
        <Button type="submit" withIcon disabled={submit.isPending}>
          {submit.isPending ? t('offer.sending') : t('offer.send')}
        </Button>
        <Button variant="secondary" onClick={close} disabled={submit.isPending}>
          {t('offer.cancel')}
        </Button>
      </div>
    </form>
  )
}

const SENT_FIELDS = ['pricePerUnit', 'quantity', 'lastDay', 'notes'] as const

/** The fields of the form that a 400 answer of the server names */
function refusedFields(error: Error) {
  if (!(error instanceof ApiError) || error.status !== 400) return []
  const { errors = [] } = (error.body ?? {}) as { errors?: { field?: string }[] }
  return SENT_FIELDS.filter((name) => errors.some(({ field }) => field === name))
}
