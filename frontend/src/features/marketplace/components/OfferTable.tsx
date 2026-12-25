import { useTranslation } from 'react-i18next'
import { Badge, Button, Table, type TableColumn } from '../../../components/ui'
import { formatRupees } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { OfferAnswer } from '../api/mutations'
import type { Listing, ReceivedOffer } from '../api/queries'
import { isOver } from './offerTime'
import styles from './OfferTable.module.css'
import { OpenUntil } from './OpenUntil'

type OfferTableProps = {
  listing: Listing
  offers: ReceivedOffer[]
  now: Date
  /** The farmer wants to accept or reject an offer. The next step asks to confirm. */
  onAnswer: (offer: ReceivedOffer, answer: OfferAnswer) => void
  /** The button that a keyboard user goes on from, after going back from the next step */
  focused?: { offerId?: number; answer: OfferAnswer }
}

/**
 * The terms of the offers in columns, all in the unit of the listing (ATC-065), with buttons to accept
 * or reject each one (ATC-066). An offer whose time is over has no buttons (ATC-067).
 */
export function OfferTable({ listing, offers, now, onAnswer, focused }: Readonly<OfferTableProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const unit = nameIn(listing.unit, i18n.language)
  const tooMuch = (offer: ReceivedOffer) => (offer.quantity ?? 0) > (listing.quantityAvailable ?? 0)
  const canSell = listing.status === 'ACTIVE' || listing.status === 'PAUSED'

  const answerButton = (offer: ReceivedOffer, answer: OfferAnswer) => (
    <Button
      variant={answer === 'accept' ? 'primary' : 'secondary'}
      className={styles.answer}
      autoFocus={focused?.offerId === offer.id && focused?.answer === answer}
      aria-label={t(`answer.${answer}For`, { number: offer.number })}
      onClick={() => onAnswer(offer, answer)}
    >
      {t(`answer.${answer}`)}
    </Button>
  )

  const columns: TableColumn<ReceivedOffer>[] = [
    { header: t('compare.column.number'), cell: (offer) => offer.number },
    {
      header: t('compare.column.price', { unit }),
      cell: (offer) => (
        <span className={styles.amount}>{formatRupees(offer.pricePerUnit ?? 0)}</span>
      ),
      align: 'end',
    },
    {
      header: t('compare.column.quantity'),
      cell: (offer) => (
        <span className={styles.stack}>
          {`${formatQuantity(offer.quantity ?? 0)} ${unit}`}
          {tooMuch(offer) && <Badge tone="alert">{t('compare.tooMuch')}</Badge>}
        </span>
      ),
      align: 'end',
    },
    {
      header: t('compare.column.total'),
      cell: (offer) => (
        <strong className={styles.amount}>{formatRupees(offer.totalValue ?? 0)}</strong>
      ),
      align: 'end',
    },
    {
      header: t('compare.column.openUntil'),
      cell: (offer) => <OpenUntil offer={offer} now={now} />,
    },
    {
      header: t('compare.column.buyer'),
      // Nobody can be verified yet. The real status from the server comes with ATC-091
      cell: () => <Badge>{t('details.notVerified')}</Badge>,
    },
    {
      header: t('compare.column.notes'),
      cell: (offer) => <span className={styles.notes}>{offer.notes ?? t('compare.noNotes')}</span>,
    },
    {
      header: t('answer.column'),
      // The server refuses these too. The marks on the screen say why there is no button
      cell: (offer) =>
        isOver(offer, now) ? (
          t('answer.over')
        ) : (
          <span className={styles.answers}>
            {canSell && !tooMuch(offer) && answerButton(offer, 'accept')}
            {answerButton(offer, 'reject')}
          </span>
        ),
    },
  ]

  return (
    <Table
      wide
      caption={t('compare.caption')}
      columns={columns}
      rows={offers}
      rowKey={(offer) => offer.id ?? 0}
    />
  )
}
