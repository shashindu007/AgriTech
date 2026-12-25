import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { PriceKindLabel } from '../../../components/price/PriceKindLabel'
import { Alert, Button, Tile } from '../../../components/ui'
import { formatRupees } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import { useWithdrawOffer, type Offer } from '../api/mutations'
import type { FoundListing } from '../api/queries'
import styles from './ListingCard.module.css'
import type { OfferNews } from './ListingOffer'
import { OfferForm } from './OfferForm'
import offerStyles from './OfferForm.module.css'
import { isOver } from './offerTime'
import { OpenUntil } from './OpenUntil'

type MyOfferProps = {
  listing: FoundListing
  offer: Offer
  now: Date
  /** The buyer starts to change or withdraw the offer */
  onStart: () => void
  /** The buyer goes back without changing or withdrawing it */
  onCancel: () => void
  /** What happened, and the offer when it is still open */
  onDone: (news: OfferNews, offer?: Offer) => void
}

/**
 * The buyer's open offer on a listing, with buttons to change or withdraw it (ATC-064). Withdrawing
 * cannot be undone, so it asks first. When its time is over, there is nothing to change (ATC-067).
 */
export function MyOffer({
  listing,
  offer,
  now,
  onStart,
  onCancel,
  onDone,
}: Readonly<MyOfferProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const [open, setOpen] = useState<'change' | 'withdraw'>()
  /** The step that was cancelled: a keyboard user goes on from its button */
  const [cancelled, setCancelled] = useState<typeof open>()
  const unit = nameIn(offer.unit, i18n.language)
  const over = isOver(offer, now)

  const start = (step: typeof open) => {
    onStart()
    setOpen(step)
  }
  const cancel = () => {
    setCancelled(open)
    setOpen(undefined)
    onCancel()
  }

  if (open === 'change') {
    return (
      <OfferForm
        listing={listing}
        offer={offer}
        onSaved={(saved) => {
          setCancelled(undefined)
          setOpen(undefined)
          onDone('changed', saved)
        }}
        onClosed={() => onDone('closed')}
        onCancel={cancel}
      />
    )
  }

  const facts = [
    { label: t('mine.price', { unit }), value: formatRupees(offer.pricePerUnit ?? 0) },
    { label: t('mine.quantity'), value: `${formatQuantity(offer.quantity ?? 0)} ${unit}` },
    { label: t('offer.total'), value: formatRupees(offer.totalValue ?? 0) },
    { label: t('mine.openUntil'), value: <OpenUntil offer={offer} now={now} /> },
  ]
  return (
    <>
      <Tile className={offerStyles.mine}>
        <div className={styles.details}>
          <h4 className={offerStyles.title}>{t('offer.formTitle')}</h4>
          <PriceKindLabel kind="offer" />
        </div>
        <dl className={styles.facts}>
          {facts.map((fact) => (
            <div key={fact.label}>
              <dt>{fact.label}</dt>
              <dd>{fact.value}</dd>
            </div>
          ))}
          {offer.notes && (
            <div className={offerStyles.notes}>
              <dt>{t('mine.notes')}</dt>
              <dd>{offer.notes}</dd>
            </div>
          )}
        </dl>
        <p className={styles.details}>{t(over ? 'mine.over' : 'mine.notSale')}</p>
      </Tile>
      {open === 'withdraw' && (
        <WithdrawOffer
          offer={offer}
          onWithdrawn={() => onDone('withdrawn')}
          onClosed={() => onDone('closed')}
          onCancel={cancel}
        />
      )}
      {!open && !over && (
        <div className={styles.actions}>
          <Button
            variant="secondary"
            autoFocus={cancelled === 'change'}
            onClick={() => start('change')}
          >
            {t('mine.change')}
          </Button>
          <Button
            variant="secondary"
            autoFocus={cancelled === 'withdraw'}
            onClick={() => start('withdraw')}
          >
            {t('mine.withdraw')}
          </Button>
        </div>
      )}
    </>
  )
}

type WithdrawOfferProps = {
  offer: Offer
  onWithdrawn: () => void
  onClosed: () => void
  onCancel: () => void
}

function WithdrawOffer({ offer, onWithdrawn, onClosed, onCancel }: Readonly<WithdrawOfferProps>) {
  const { t } = useTranslation('marketplace')
  const withdraw = useWithdrawOffer(offer.id ?? 0)
  const confirm = () =>
    withdraw.mutate(undefined, {
      onSuccess: onWithdrawn,
      onError: (error) => {
        if (error instanceof ApiError && error.code === 'OFFER_CLOSED') onClosed()
      },
    })

  return (
    <>
      <Alert tone="warning">{t('mine.withdrawText')}</Alert>
      {withdraw.isError && <Alert tone="error">{t('mine.problem.withdrawFailed')}</Alert>}
      <div className={styles.actions}>
        <Button onClick={confirm} disabled={withdraw.isPending}>
          {withdraw.isPending ? t('mine.withdrawing') : t('mine.withdrawConfirm')}
        </Button>
        <Button autoFocus variant="secondary" onClick={onCancel} disabled={withdraw.isPending}>
          {t('mine.keep')}
        </Button>
      </div>
    </>
  )
}
