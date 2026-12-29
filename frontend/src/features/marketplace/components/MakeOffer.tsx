import { useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { LazyPart } from '../../../components/status/LazyPart'
import { Alert, Button } from '../../../components/ui'
import { formatRupees, formatUpdatedAt } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { Offer } from '../api/mutations'
import type { FoundListing } from '../api/queries'
import styles from './ListingCard.module.css'

type MakeOfferProps = {
  listing: FoundListing
  /** Set when the screen itself shows the offer after it was sent */
  onSent?: (offer: Offer) => void
}

/**
 * The button on a listing that opens the offer form, and the message after the offer was sent
 * (ATC-063). The server lets only buyers send an offer.
 */
export function MakeOffer({ listing, onSent }: Readonly<MakeOfferProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const [open, setOpen] = useState(false)
  const [cancelled, setCancelled] = useState(false)
  const [sent, setSent] = useState<Offer>()

  if (sent) return <OfferSent offer={sent} />
  if (open) {
    return (
      <LazyPart name="offer form" download={() => import('./OfferForm')}>
        {({ OfferForm }) => (
          <OfferForm
            listing={listing}
            onSaved={onSent ?? setSent}
            onCancel={() => {
              setOpen(false)
              setCancelled(true)
            }}
          />
        )}
      </LazyPart>
    )
  }
  return (
    <div className={styles.actions}>
      <Button
        withIcon
        // The form is gone, so a keyboard user goes on from the button that opened it
        autoFocus={cancelled}
        aria-label={t('offer.makeFor', { crop: nameIn(listing.crop, i18n.language) })}
        onClick={() => setOpen(true)}
      >
        {t('offer.make')}
      </Button>
    </div>
  )
}

function OfferSent({ offer }: Readonly<{ offer: Offer }>) {
  const { t, i18n } = useTranslation('marketplace')
  const box = useRef<HTMLDivElement>(null)
  // The form with the focus is gone, so the message takes it, and a screen reader reads it
  useEffect(() => box.current?.focus(), [])
  return (
    <div ref={box} tabIndex={-1}>
      <Alert tone="success" title={t('offer.sentTitle')}>
        {t('offer.sentText', {
          quantity: `${formatQuantity(offer.quantity ?? 0)} ${nameIn(offer.unit, i18n.language)}`,
          total: formatRupees(offer.totalValue ?? 0),
          expires: formatUpdatedAt(offer.expiresAt ?? ''),
        })}
      </Alert>
    </div>
  )
}
