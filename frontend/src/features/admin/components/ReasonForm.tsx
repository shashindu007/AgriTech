import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Button, Chip, Textarea } from '../../../components/ui'
import { reasonSchema, type ReasonValues } from '../schemas/verificationSchema'
import styles from './Verification.module.css'

const QUICK_REASONS = {
  reject: ['photo', 'number', 'missing'],
  remove: ['untrue', 'abuse'],
} as const

type ReasonFormProps = {
  action: 'reject' | 'remove'
  name: string
  saving: boolean
  onSubmit: (reason: string) => void
  onCancel: () => void
}

/** The reason for refusing a request or removing a badge. The user reads it. */
export function ReasonForm({
  action,
  name,
  saving,
  onSubmit,
  onCancel,
}: Readonly<ReasonFormProps>) {
  const { t } = useTranslation('admin')
  const {
    register,
    handleSubmit,
    setValue,
    formState: { errors },
  } = useForm<ReasonValues>({
    resolver: zodResolver(reasonSchema),
    defaultValues: { reason: '' },
  })

  return (
    <form
      className={styles.step}
      noValidate
      onSubmit={(event) => void handleSubmit(({ reason }) => onSubmit(reason))(event)}
    >
      <div className={styles.chips} role="group" aria-label={t('verification.quickReasons')}>
        {QUICK_REASONS[action].map((key) => (
          <Chip
            key={key}
            onClick={() =>
              setValue('reason', t(`verification.quickReason.${key}`), { shouldValidate: true })
            }
          >
            {t(`verification.quickReason.${key}`)}
          </Chip>
        ))}
      </div>
      <Textarea
        label={t('verification.reason')}
        hint={t('verification.reasonHint')}
        error={errors.reason && t('verification.reasonRequired')}
        rows={3}
        maxLength={500}
        autoFocus
        {...register('reason')}
      />
      <div className={styles.buttons}>
        <Button type="submit" disabled={saving}>
          {saving ? t('verification.saving') : t(`verification.${action}Yes`, { name })}
        </Button>
        <Button variant="secondary" disabled={saving} onClick={onCancel}>
          {t('verification.cancel')}
        </Button>
      </div>
    </form>
  )
}
