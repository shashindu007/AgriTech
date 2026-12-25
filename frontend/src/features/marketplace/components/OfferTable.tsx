import { useTranslation } from 'react-i18next'
import { Badge, Table, type TableColumn } from '../../../components/ui'
import { formatRupees, formatUpdatedAt } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { Listing, ReceivedOffer } from '../api/queries'
import styles from './OfferTable.module.css'

type OfferTableProps = {
  listing: Listing
  offers: ReceivedOffer[]
}

/** The terms of the offers in columns, all in the unit of the listing (ATC-065). */
export function OfferTable({ listing, offers }: Readonly<OfferTableProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const unit = nameIn(listing.unit, i18n.language)

  const columns: TableColumn<ReceivedOffer>[] = [
    { header: t('compare.column.number'), cell: (offer) => offer.number },
    {
      header: t('compare.column.price', { unit }),
      cell: (offer) => formatRupees(offer.pricePerUnit ?? 0),
      align: 'end',
    },
    {
      header: t('compare.column.quantity'),
      cell: (offer) => (
        <span className={styles.stack}>
          {`${formatQuantity(offer.quantity ?? 0)} ${unit}`}
          {(offer.quantity ?? 0) > (listing.quantityAvailable ?? 0) && (
            <Badge tone="alert">{t('compare.tooMuch')}</Badge>
          )}
        </span>
      ),
      align: 'end',
    },
    {
      header: t('compare.column.total'),
      cell: (offer) => (
        <strong className={styles.total}>{formatRupees(offer.totalValue ?? 0)}</strong>
      ),
      align: 'end',
    },
    {
      header: t('compare.column.openUntil'),
      cell: (offer) => formatUpdatedAt(offer.expiresAt ?? ''),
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
  ]

  return (
    <Table
      caption={t('compare.caption')}
      columns={columns}
      rows={offers}
      rowKey={(offer) => offer.id ?? 0}
    />
  )
}
