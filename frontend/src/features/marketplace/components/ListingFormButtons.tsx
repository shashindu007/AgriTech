import { useTranslation } from 'react-i18next'
import { Button } from '../../../components/ui'
import styles from './ListingForm.module.css'

type ListingFormButtonsProps = {
  pending: boolean
  /** A photo is still being sent, so saving now would leave it out */
  uploading: boolean
  onCancel: () => void
  /** The text of the save button; "Save draft" when left out */
  saveLabel?: string
}

export function ListingFormButtons({
  pending,
  uploading,
  onCancel,
  saveLabel,
}: Readonly<ListingFormButtonsProps>) {
  const { t } = useTranslation('marketplace')
  return (
    <div className={styles.buttons}>
      <Button type="submit" disabled={pending || uploading}>
        {pending ? t('listing.saving') : (saveLabel ?? t('listing.save'))}
      </Button>
      <Button variant="secondary" onClick={onCancel} disabled={pending}>
        {t('listing.cancel')}
      </Button>
    </div>
  )
}
