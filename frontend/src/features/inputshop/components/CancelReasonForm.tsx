import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Alert, Button, Textarea } from '../../../components/ui'
import { markRefusedFields } from '../../../lib/refusedFields'
import {
  cancelReasonSchema,
  REASON_MAX,
  type CancelReasonValues,
  type ReasonErrorKey,
} from '../schemas/cancelReasonSchema'
import styles from './Products.module.css'

type CancelReasonFormProps = {
  saving: boolean
  /** @param markRefused marks the reason as wrong, when only the server refuses it */
  onSend: (reason: string, markRefused: () => void) => void
  onKeep: () => void
}

/** Why the dealer cancels an order (ATC-083). The farmer reads it. */
export function CancelReasonForm({ saving, onSend, onKeep }: Readonly<CancelReasonFormProps>) {
  const { t } = useTranslation('dealerOrders')
  const {
    register,
    handleSubmit,
    setError,
    getFieldState,
    formState: { errors },
  } = useForm<CancelReasonValues>({
    resolver: zodResolver(cancelReasonSchema),
    defaultValues: { reason: '' },
  })
  const errorKey = errors.reason?.message as ReasonErrorKey | undefined
  const markRefused = () =>
    markRefusedFields(
      { setError, getFieldState },
      ['reason'],
      'notAccepted' satisfies ReasonErrorKey,
    )

  return (
    <form
      className={styles.form}
      noValidate
      onSubmit={(event) => void handleSubmit(({ reason }) => onSend(reason, markRefused))(event)}
    >
      <Alert>{t('cancel.warning')}</Alert>
      <Textarea
        rows={3}
        label={t('cancel.reason')}
        hint={t('cancel.reasonHint')}
        // The button that opened the form is gone
        autoFocus
        error={errorKey && t(`cancel.error.${errorKey}`, { max: REASON_MAX })}
        {...register('reason')}
      />
      <div className={styles.buttons}>
        <Button type="submit" disabled={saving}>
          {t(saving ? 'step.saving' : 'cancel.send')}
        </Button>
        <Button variant="secondary" onClick={onKeep} disabled={saving}>
          {t('cancel.keep')}
        </Button>
      </div>
    </form>
  )
}
