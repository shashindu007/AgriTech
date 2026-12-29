import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Button, Input } from '../../../components/ui'
import { daysAfter, todayInSriLanka } from '../../../lib/format'
import { markRefusedFields } from '../../../lib/refusedFields'
import {
  COLLECTION_MAX_DAYS,
  collectionDateSchema,
  type CollectionDateErrorKey,
  type CollectionDateValues,
} from '../schemas/orderSchemas'
import formStyles from './ListingForm.module.css'
import offerStyles from './OfferForm.module.css'

type CollectionDateFormProps = {
  /** The date that is suggested now, when the farmer changes it */
  current?: string | null
  saving: boolean
  /** @param markRefused marks the date as wrong, when only the server refuses it */
  onSend: (date: string, markRefused: () => void) => void
  /** Missing when there is nothing to go back to: no date is suggested yet */
  onCancel?: () => void
}

/** The farmer suggests the day on which the buyer can collect the produce (ATC-070). */
export function CollectionDateForm({
  current,
  saving,
  onSend,
  onCancel,
}: Readonly<CollectionDateFormProps>) {
  const { t } = useTranslation('marketplace')
  const today = todayInSriLanka()
  const {
    register,
    handleSubmit,
    setError,
    getFieldState,
    formState: { errors },
  } = useForm<CollectionDateValues>({
    resolver: zodResolver(collectionDateSchema(today)),
    defaultValues: { collectionDate: current ?? '' },
  })
  const errorKey = errors.collectionDate?.message as CollectionDateErrorKey | undefined
  const markRefused = () =>
    markRefusedFields(
      { setError, getFieldState },
      ['collectionDate'],
      'dateInvalid' satisfies CollectionDateErrorKey,
    )

  return (
    <form
      className={`${formStyles.form} ${offerStyles.form}`}
      noValidate
      onSubmit={(event) =>
        void handleSubmit(({ collectionDate }) => onSend(collectionDate, markRefused))(event)
      }
    >
      <Input
        label={t('orders.date.plain')}
        hint={t('orders.dateHint')}
        type="date"
        min={today}
        max={daysAfter(today, COLLECTION_MAX_DAYS)}
        // The button that opened the form is gone
        autoFocus={onCancel !== undefined}
        error={errorKey && t(`orders.error.${errorKey}`, { days: COLLECTION_MAX_DAYS })}
        {...register('collectionDate')}
      />
      <div className={formStyles.buttons}>
        <Button type="submit" disabled={saving}>
          {t(saving ? 'answer.saving' : 'orders.send')}
        </Button>
        {onCancel && (
          <Button variant="secondary" onClick={onCancel} disabled={saving}>
            {t('offer.cancel')}
          </Button>
        )}
      </div>
    </form>
  )
}
