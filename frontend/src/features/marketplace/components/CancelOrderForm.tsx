import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Button, Textarea } from '../../../components/ui'
import { markRefusedFields } from '../../../lib/refusedFields'
import {
  CANCEL_REASON_MAX,
  cancelOrderSchema,
  type CancelOrderErrorKey,
  type CancelOrderValues,
} from '../schemas/orderSchemas'
import formStyles from './ListingForm.module.css'
import offerStyles from './OfferForm.module.css'

type CancelOrderFormProps = {
  saving: boolean
  /** @param markRefused marks the reason as wrong, when only the server refuses it */
  onSend: (reason: string, markRefused: () => void) => void
  onKeep: () => void
}

/** Why the farmer or the buyer cancels their order (ATC-074). */
export function CancelOrderForm({ saving, onSend, onKeep }: Readonly<CancelOrderFormProps>) {
  const { t } = useTranslation('marketplace')
  const {
    register,
    handleSubmit,
    setError,
    getFieldState,
    formState: { errors },
  } = useForm<CancelOrderValues>({
    resolver: zodResolver(cancelOrderSchema),
    defaultValues: { reason: '' },
  })
  const errorKey = errors.reason?.message as CancelOrderErrorKey | undefined
  const markRefused = () =>
    markRefusedFields(
      { setError, getFieldState },
      ['reason'],
      'notAccepted' satisfies CancelOrderErrorKey,
    )

  return (
    <form
      className={`${formStyles.form} ${offerStyles.form}`}
      noValidate
      onSubmit={(event) => void handleSubmit(({ reason }) => onSend(reason, markRefused))(event)}
    >
      <Textarea
        rows={3}
        label={t('orders.cancel.reason')}
        hint={t('orders.cancel.reasonHint')}
        // The button that opened the form is gone
        autoFocus
        error={errorKey && t(`orders.cancel.error.${errorKey}`, { max: CANCEL_REASON_MAX })}
        {...register('reason')}
      />
      <div className={formStyles.buttons}>
        <Button type="submit" disabled={saving}>
          {t(saving ? 'answer.saving' : 'orders.cancel.send')}
        </Button>
        <Button variant="secondary" onClick={onKeep} disabled={saving}>
          {t('orders.cancel.keep')}
        </Button>
      </div>
    </form>
  )
}
