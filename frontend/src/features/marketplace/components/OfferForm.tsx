import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useId, useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { PriceKindLabel } from '../../../components/price/PriceKindLabel'
import { Alert, Button, CardSubheading, Input, Textarea, Tile } from '../../../components/ui'
import { daysAfter, formatRupees, todayInSriLanka } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import { useSaveOffer, type Offer } from '../api/mutations'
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
  /** The open offer to change (ATC-064). Without it, the form sends a new offer. */
  offer?: Offer
  onSaved: (offer: Offer) => void
  /** The offer to change was answered or is over, so there is nothing to change any more */
  onClosed?: () => void
  onCancel: () => void
}

/**
 * A buyer's offer on a listing: price, quantity, last day and notes (ATC-063). The buyer sees the
 * total, and before a first offer also the marketplace terms (ATC-068). The server calculates the
 * total again.
 */
export function OfferForm({
  listing,
  offer: currentOffer,
  onSaved,
  onClosed,
  onCancel,
}: Readonly<OfferFormProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const agreeErrorId = useId()
  const today = todayInSriLanka()
  const unit = nameIn(listing.unit, i18n.language)
  const available = listing.quantityAvailable ?? 0
  const minimum = listing.minOrderQuantity
  const withUnit = (amount: number) => `${formatQuantity(amount)} ${unit}`

  // The offer as it was when the form opened. A newer version may be loaded while the buyer types, but
  // the fields still have the old values, so the server must hear about the old version.
  const [offer] = useState(currentOffer)
  const save = useSaveOffer(listing.id ?? 0, offer)
  const reloadListings = useReloadListings()
  const {
    control,
    register,
    handleSubmit,
    setError,
    setFocus,
    trigger,
    formState: { errors, isSubmitted },
  } = useForm<OfferValues>({
    resolver: zodResolver(
      offerSchema({ today, available, minimum, counted: listing.unitKind === 'COUNT' }),
    ),
    defaultValues: offer
      ? currentValues(offer)
      : { pricePerUnit: '', quantity: '', lastDay: '', notes: '', agree: false },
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
    const { status = 0, code } = save.error instanceof ApiError ? save.error : {}
    if (status === 400) return 'offer.problem.checkFields'
    if (status === 401 || status === 403) return 'offer.problem.noAccess'
    if (offer) {
      if (status === 404) return 'mine.problem.notForSale'
      if (code === 'OFFER_CHANGED') return 'mine.problem.changedElsewhere'
      return status === 409 ? 'mine.problem.notEnough' : 'mine.problem.changeFailed'
    }
    if (status === 404) return 'offer.problem.notForSale'
    if (code === 'OFFER_EXISTS') return 'offer.problem.exists'
    if (code === 'OWN_LISTING') return 'offer.problem.ownListing'
    return status === 409 ? 'offer.problem.notEnough' : 'offer.problem.sendFailed'
  }

  /** Marks the fields the server refused. When our own rule finds the mistake, its message says more. */
  const markRefused = async (error: Error) => {
    const refused = refusedFields(error)
    for (const name of refused) {
      if (await trigger(name)) setError(name, { message: 'notAccepted' satisfies OfferErrorKey })
    }
    if (refused[0]) setFocus(refused[0])
  }

  const close = () => {
    // An open offer can still be withdrawn when the listing is not for sale, so its page stays
    const gone = !offer && save.error instanceof ApiError && save.error.status === 404
    if (gone) void reloadListings()
    onCancel()
  }

  const onSubmit = handleSubmit((values) =>
    save.mutate(
      {
        pricePerUnit: Number(values.pricePerUnit),
        quantity: Number(values.quantity),
        lastDay: values.lastDay,
        notes: values.notes || null,
      },
      {
        onSuccess: onSaved,
        onError: (error) => {
          if (error instanceof ApiError && error.code === 'OFFER_CLOSED') onClosed?.()
          else void markRefused(error)
        },
      },
    ),
  )

  return (
    <form
      className={`${formStyles.form} ${styles.form}`}
      onSubmit={(event) => void onSubmit(event)}
      noValidate
    >
      <CardSubheading className={styles.title}>
        {t(offer ? 'mine.changeTitle' : 'offer.formTitle')}
      </CardSubheading>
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
      {!offer && (
        <>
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
        </>
      )}
      {save.isError && <Alert tone="error">{t(problemKey())}</Alert>}
      <div className={formStyles.buttons}>
        <Button type="submit" withIcon disabled={save.isPending}>
          {save.isPending ? t('offer.sending') : t(offer ? 'change.saveEdit' : 'offer.send')}
        </Button>
        <Button variant="secondary" onClick={close} disabled={save.isPending}>
          {t('offer.cancel')}
        </Button>
      </div>
    </form>
  )
}

/** The form with the values of the offer. The terms were accepted when it was sent. */
function currentValues(offer: Offer): OfferValues {
  return {
    pricePerUnit: String(offer.pricePerUnit),
    quantity: String(offer.quantity),
    // The offer ends at the end of its last day in Sri Lanka
    lastDay: todayInSriLanka(new Date(offer.expiresAt ?? '')),
    notes: offer.notes ?? '',
    agree: true,
  }
}

const SENT_FIELDS = ['pricePerUnit', 'quantity', 'lastDay', 'notes'] as const

/** The fields of the form that a 400 answer of the server names */
function refusedFields(error: Error) {
  if (!(error instanceof ApiError) || error.status !== 400) return []
  const { errors = [] } = (error.body ?? {}) as { errors?: { field?: string }[] }
  return SENT_FIELDS.filter((name) => errors.some(({ field }) => field === name))
}
