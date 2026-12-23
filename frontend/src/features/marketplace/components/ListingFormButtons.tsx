import { useTranslation } from 'react-i18next'
import { Button } from '../../../components/ui'
import styles from './ListingForm.module.css'

type ListingFormButtonsProps = { pending: boolean; onCancel: () => void }

export function ListingFormButtons({ pending, onCancel }: Readonly<ListingFormButtonsProps>) {
  const { t } = useTranslation('marketplace')
  return (
    <div className={styles.buttons}>
      <Button type="submit" disabled={pending}>
        {pending ? t('listing.saving') : t('listing.save')}
      </Button>
      <Button variant="secondary" onClick={onCancel} disabled={pending}>
        {t('listing.cancel')}
      </Button>
    </div>
  )
}
