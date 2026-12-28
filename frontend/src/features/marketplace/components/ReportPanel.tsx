import { useEffect, useRef } from 'react'
import { useTranslation } from 'react-i18next'
import { LazyPart } from '../../../components/status/LazyPart'
import { Alert, Button, Card } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { FoundListing } from '../api/queries'
import styles from './ReportPanel.module.css'

type ReportPanelProps = {
  /** The listing as it was when the user chose Report. It may be gone from the results now. */
  listing: FoundListing
  sent: boolean
  onSent: () => void
  onClose: () => void
}

/**
 * The report form for one listing, and the confirmation after it (ATC-062). It is not inside the
 * search results: when they load again without this listing, the text of the user is still there.
 */
export function ReportPanel({ listing, sent, onSent, onClose }: Readonly<ReportPanelProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const language = i18n.language
  const panel = useRef<HTMLDivElement>(null)
  // The button that was used is gone, so the panel takes the focus. The browser also scrolls to it.
  useEffect(() => panel.current?.focus(), [listing.id, sent])

  const about = [
    nameIn(listing.crop, language),
    `${formatQuantity(listing.quantityAvailable ?? 0)} ${nameIn(listing.unit, language)}`,
    nameIn(listing.district, language),
  ].join(' · ')

  return (
    <div
      ref={panel}
      tabIndex={-1}
      role="group"
      aria-label={t('reportForm.title')}
      className={styles.panel}
    >
      <Card title={t('reportForm.title')} className={styles.card}>
        <p className={styles.about}>{t('reportForm.about', { listing: about })}</p>
        {sent ? (
          <>
            <Alert tone="success" title={t('reportForm.sentTitle')}>
              {t('reportForm.sentText')}
            </Alert>
            <Button variant="secondary" className={styles.close} onClick={onClose}>
              {t('reportForm.close')}
            </Button>
          </>
        ) : (
          <LazyPart name="report form" download={() => import('./ReportForm')}>
            {({ ReportForm }) => (
              <ReportForm listingId={listing.id ?? 0} onSent={onSent} onCancel={onClose} />
            )}
          </LazyPart>
        )}
      </Card>
    </div>
  )
}
