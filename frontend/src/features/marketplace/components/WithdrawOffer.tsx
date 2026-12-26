import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button } from '../../../components/ui'
import { useWithdrawOffer } from '../api/mutations'
import styles from './ListingCard.module.css'

type WithdrawOfferProps = {
  offerId: number
  onWithdrawn: () => void
  onClosed: () => void
  onCancel: () => void
}

/**
 * Asks before an open offer is taken back, because that cannot be undone (ATC-064). Used on the page
 * of the listing and in the buyer's own list (ATC-073).
 */
export function WithdrawOffer({
  offerId,
  onWithdrawn,
  onClosed,
  onCancel,
}: Readonly<WithdrawOfferProps>) {
  const { t } = useTranslation('marketplace')
  const withdraw = useWithdrawOffer(offerId)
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
