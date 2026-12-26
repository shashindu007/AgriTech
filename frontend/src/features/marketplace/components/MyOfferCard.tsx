import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { PriceKindLabel } from '../../../components/price/PriceKindLabel'
import { Badge, Button, Card, Tile } from '../../../components/ui'
import { formatRupees, formatUpdatedAt } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { MyOffer } from '../api/queries'
import type { OfferStatus } from '../hooks/useOffersAddress'
import styles from './ListingCard.module.css'
import offerStyles from './OfferForm.module.css'
import { WithdrawOffer } from './WithdrawOffer'

const TONES = {
  PENDING: 'neutral',
  ACCEPTED: 'green',
  REJECTED: 'error',
  EXPIRED: 'neutral',
  WITHDRAWN: 'neutral',
} as const satisfies Record<OfferStatus, string>

type MyOfferCardProps = {
  offer: MyOffer
  /** The buyer starts to withdraw an offer */
  onStart: () => void
  /** The offer is withdrawn, or it was closed in the meantime */
  onDone: (news: 'withdrawn' | 'closed') => void
}

/**
 * One offer in the buyer's own list (ATC-073), with what the buyer can do now. An open offer can be
 * withdrawn here also when the listing is not for sale, because then its page cannot be opened.
 */
export function MyOfferCard({ offer, onStart, onDone }: Readonly<MyOfferCardProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const [step, setStep] = useState<'withdraw' | 'cancelled'>()
  const language = i18n.language
  const status = offer.status ?? 'PENDING'
  const crop = nameIn(offer.crop, language)
  const unit = nameIn(offer.unit, language)
  const place = [nameIn(offer.variety, language), nameIn(offer.district, language)].filter(Boolean)

  const facts = [
    { label: t('mine.price', { unit }), value: formatRupees(offer.pricePerUnit ?? 0) },
    { label: t('mine.quantity'), value: `${formatQuantity(offer.quantity ?? 0)} ${unit}` },
    { label: t('offer.total'), value: formatRupees(offer.totalValue ?? 0) },
  ]
  // The last day says nothing about an offer that was answered or withdrawn before it
  if (status === 'PENDING' || status === 'EXPIRED') {
    facts.push({
      label: t(status === 'PENDING' ? 'mine.openUntil' : 'offers.endedAt'),
      value: formatUpdatedAt(offer.expiresAt ?? ''),
    })
  }

  return (
    <Card
      title={crop}
      className={styles.card}
      action={<Badge tone={TONES[status]}>{t(`offers.status.${status}`)}</Badge>}
    >
      <div className={styles.details}>
        <PriceKindLabel kind="offer" />
        <span>{place.join(' · ')}</span>
        {offer.endsSoon && <Badge tone="alert">{t('offers.endsSoon')}</Badge>}
      </div>
      <Tile>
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
      </Tile>
      <p className={styles.details}>{t(`offers.about.${status}`)}</p>
      {!offer.listingForSale && (
        <p className={styles.details}>
          {t(status === 'PENDING' ? 'offers.notForSaleOpen' : 'offers.notForSale')}
        </p>
      )}
      {step === 'withdraw' ? (
        <WithdrawOffer
          offerId={offer.id ?? 0}
          // The step closes at once, so "Yes, withdraw" cannot be tapped a second time
          onWithdrawn={() => {
            setStep(undefined)
            onDone('withdrawn')
          }}
          onClosed={() => {
            setStep(undefined)
            onDone('closed')
          }}
          onCancel={() => setStep('cancelled')}
        />
      ) : (
        <div className={styles.actions}>
          {listingLink()}
          {status === 'PENDING' && (
            <Button
              variant="secondary"
              // After "Keep my offer" a keyboard user goes on from here
              autoFocus={step === 'cancelled'}
              aria-label={t('offers.withdrawFor', { crop })}
              onClick={() => {
                onStart()
                setStep('withdraw')
              }}
            >
              {t('mine.withdraw')}
            </Button>
          )}
        </div>
      )}
    </Card>
  )

  /** The listing has a page only while it is for sale */
  function listingLink() {
    if (!offer.listingForSale) return null
    let action: 'change' | 'again' | 'see' = 'see'
    if (status === 'PENDING') action = 'change'
    else if (offer.canOfferAgain) action = 'again'
    return (
      <Link
        to={`/market/listings/${String(offer.listingId)}`}
        className={styles.open}
        aria-label={t(`offers.link.${action}For`, { crop })}
      >
        {t(`offers.link.${action}`)}
      </Link>
    )
  }
}
