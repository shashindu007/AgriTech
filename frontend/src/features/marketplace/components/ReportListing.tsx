import { useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert, Button } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import type { FoundListing } from '../api/queries'
import styles from './ListingCard.module.css'
import { ReportForm } from './ReportForm'

type Step = 'closed' | 'open' | 'cancelled' | 'sent'

/** The button on a listing that opens the report form, and the confirmation after it (ATC-062). */
export function ReportListing({ listing }: Readonly<{ listing: FoundListing }>) {
  const { t, i18n } = useTranslation('marketplace')
  const [step, setStep] = useState<Step>('closed')

  if (step === 'sent') return <ReportSent />
  if (step === 'open') {
    return (
      <ReportForm
        listingId={listing.id ?? 0}
        onSent={() => setStep('sent')}
        onCancel={() => setStep('cancelled')}
      />
    )
  }
  return (
    <div className={styles.actions}>
      <Button
        variant="secondary"
        // The form is gone, so a keyboard user goes on from the button that opened it
        autoFocus={step === 'cancelled'}
        aria-label={t('reportForm.buttonFor', { crop: nameIn(listing.crop, i18n.language) })}
        onClick={() => setStep('open')}
      >
        {t('reportForm.button')}
      </Button>
    </div>
  )
}

function ReportSent() {
  const { t } = useTranslation('marketplace')
  const box = useRef<HTMLDivElement>(null)
  // The form with the focus is gone, so the message takes it, and a screen reader reads it
  useEffect(() => box.current?.focus(), [])
  return (
    <div ref={box} tabIndex={-1}>
      <Alert tone="success" title={t('reportForm.sentTitle')}>
        {t('reportForm.sentText')}
      </Alert>
    </div>
  )
}
