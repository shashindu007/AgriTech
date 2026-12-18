import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Button, Textarea } from '../../../components/ui'
import {
  reasonSchema,
  type GuidanceErrorKey,
  type ReasonValues,
} from '../schemas/guidanceArticleSchemas'
import styles from './AdminGuidance.module.css'

type ReasonFormProps = {
  /** Label of the reason field, for example "What should be fixed?" */
  label: string
  hint?: string
  submitLabel: string
  pending: boolean
  /** Sends the step; the form is cleared when it worked */
  onSubmit: (reason: string) => Promise<unknown>
}

/**
 * A review step that needs a reason (ATC-042): sending an article back to draft, or archiving
 * published guidance. The reason is kept in the audit history.
 */
export function ReasonForm({
  label,
  hint,
  submitLabel,
  pending,
  onSubmit,
}: Readonly<ReasonFormProps>) {
  const { t } = useTranslation('guidance')
  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<ReasonValues>({ resolver: zodResolver(reasonSchema), defaultValues: { reason: '' } })

  const submit = handleSubmit(async (values) => {
    try {
      await onSubmit(values.reason)
      reset()
    } catch {
      // The page shows why it failed (ActionError)
    }
  })

  const error = errors.reason?.message
  return (
    <form className={styles.form} onSubmit={(event) => void submit(event)} noValidate>
      <Textarea
        label={label}
        hint={hint}
        rows={3}
        error={error ? t(`admin.errors.${error as GuidanceErrorKey}`) : undefined}
        {...register('reason')}
      />
      <Button type="submit" variant="secondary" disabled={pending}>
        {submitLabel}
      </Button>
    </form>
  )
}
