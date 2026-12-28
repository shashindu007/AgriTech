import { useEffect, useRef } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { PriceKindLabel } from '../../../components/price/PriceKindLabel'
import { Alert, Button, Card, Tile } from '../../../components/ui'
import { formatRupees, formatUpdatedAt } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import { useAnswerOffer, type OfferAnswer } from '../api/mutations'
import type { Listing, ReceivedOffer } from '../api/queries'
import styles from './AnswerOffer.module.css'
import cardStyles from './ListingCard.module.css'
import { MarketplaceTermsNotice } from './MarketplaceTermsNotice'
import offerStyles from './OfferForm.module.css'
import { VerifiedBadge } from './VerifiedBadge'

/** What happened to the offer: the farmer's answer was saved, or the server refused it */
export type AnswerNews = 'accepted' | 'rejected' | 'closed' | 'changed' | 'cannotSell'

type AnswerOfferProps = {
  listing: Listing
  /** The offer as the farmer saw it in the table. The server refuses the answer if it changed. */
  offer: ReceivedOffer
  answer: OfferAnswer
  /** @param orderId the new order, after an offer was accepted */
  onDone: (news: AnswerNews, orderId?: number | null) => void
  onCancel: () => void
}

/**
 * The last step before a farmer accepts or rejects an offer (ATC-066). It shows the terms of this
 * offer, and before accepting also the marketplace terms (ATC-068). Nothing is saved before the
 * farmer confirms.
 */
export function AnswerOffer({
  listing,
  offer,
  answer,
  onDone,
  onCancel,
}: Readonly<AnswerOfferProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const save = useAnswerOffer(listing.id ?? 0, offer)
  const box = useRef<HTMLDivElement>(null)
  // The table with the focus is gone. The start of this step takes it, so nobody misses the terms
  useEffect(() => box.current?.focus(), [])

  const unit = nameIn(listing.unit, i18n.language)
  const quantity = `${formatQuantity(offer.quantity ?? 0)} ${unit}`
  const number = offer.number
  const accepting = answer === 'accept'

  const facts = [
    { label: t('compare.column.price', { unit }), value: formatRupees(offer.pricePerUnit ?? 0) },
    { label: t('compare.column.quantity'), value: quantity },
    { label: t('compare.column.total'), value: formatRupees(offer.totalValue ?? 0) },
    { label: t('compare.column.openUntil'), value: formatUpdatedAt(offer.expiresAt ?? '') },
    {
      label: t('compare.column.buyer'),
      value: <VerifiedBadge verified={offer.buyerVerified} />,
    },
  ]

  const confirm = () =>
    save.mutate(answer, {
      onSuccess: ({ orderId }) => onDone(accepting ? 'accepted' : 'rejected', orderId),
      onError: (error) => {
        const refused = refusal(error)
        if (refused) onDone(refused)
      },
    })

  const confirmText = () => {
    if (save.isPending) return t('answer.saving')
    return t(accepting ? 'answer.acceptConfirm' : 'answer.rejectConfirm')
  }

  return (
    <div
      ref={box}
      className={styles.step}
      role="group"
      aria-label={t(accepting ? 'answer.acceptTitle' : 'answer.rejectTitle', { number })}
      tabIndex={-1}
    >
      <Card
        title={t(accepting ? 'answer.acceptTitle' : 'answer.rejectTitle', { number })}
        className={cardStyles.card}
      >
        <p className={cardStyles.details}>
          <PriceKindLabel kind="offer" />
          <span>{nameIn(listing.crop, i18n.language)}</span>
        </p>
        <Tile>
          <dl className={cardStyles.facts}>
            {facts.map((fact) => (
              <div key={fact.label}>
                <dt>{fact.label}</dt>
                <dd>{fact.value}</dd>
              </div>
            ))}
            <div className={offerStyles.notes}>
              <dt>{t('compare.column.notes')}</dt>
              <dd>{offer.notes ?? t('compare.noNotes')}</dd>
            </div>
          </dl>
        </Tile>
        {accepting && <MarketplaceTermsNotice />}
        <Alert tone="warning">
          {accepting ? t('answer.acceptText', { quantity }) : t('answer.rejectText')}
        </Alert>
        {save.isError && !refusal(save.error) && (
          <Alert tone="error">{t('answer.saveFailed')}</Alert>
        )}
        <div className={cardStyles.actions}>
          <Button onClick={confirm} disabled={save.isPending}>
            {confirmText()}
          </Button>
          <Button variant="secondary" onClick={onCancel} disabled={save.isPending}>
            {t('answer.back')}
          </Button>
        </div>
      </Card>
    </div>
  )
}

/** Why the server refused the answer, when trying the same again cannot help */
function refusal(error: Error): AnswerNews | undefined {
  if (!(error instanceof ApiError) || error.status !== 409) return undefined
  if (error.code === 'OFFER_CLOSED') return 'closed'
  return error.code === 'OFFER_CHANGED' ? 'changed' : 'cannotSell'
}
