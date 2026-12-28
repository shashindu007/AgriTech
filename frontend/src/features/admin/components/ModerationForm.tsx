import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Alert, Button, Textarea } from '../../../components/ui'
import type { Moderation } from '../api/moderationQueries'
import { reasonSchema, type ReasonValues } from '../schemas/verificationSchema'
import styles from './Verification.module.css'

type ModerationFormProps = {
  action: Moderation['action']
  saving: boolean
  /** What the hint says when the user reads the reason */
  userHint?: 'reasonForUser' | 'reasonForFarmer'
  onSubmit: (reason: string) => void
  onCancel: () => void
}

/** The second step of every decision: what happens then, and the reason. */
export function ModerationForm({
  action,
  saving,
  userHint = 'reasonForUser',
  onSubmit,
  onCancel,
}: Readonly<ModerationFormProps>) {
  const { t } = useTranslation('admin')
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<ReasonValues>({
    resolver: zodResolver(reasonSchema),
    defaultValues: { reason: '' },
  })
  const userReadsIt =
    action === 'WARN' ||
    action === 'HIDE_LISTING' ||
    action === 'REMOVE_LISTING' ||
    action === 'SUSPEND_USER'

  return (
    <form
      className={styles.step}
      noValidate
      onSubmit={(event) => void handleSubmit(({ reason }) => onSubmit(reason))(event)}
    >
      <p className={styles.text}>{t(`moderation.effect.${action}`)}</p>
      {action === 'REMOVE_LISTING' && <Alert tone="warning">{t('moderation.forGood')}</Alert>}
      <Textarea
        label={t('moderation.reason')}
        hint={t(`moderation.${userReadsIt ? userHint : 'reasonForAdmins'}`)}
        error={errors.reason && t('moderation.reasonRequired')}
        rows={3}
        maxLength={500}
        autoFocus
        {...register('reason')}
      />
      <div className={styles.buttons}>
        <Button type="submit" disabled={saving}>
          {saving ? t('moderation.saving') : t(`moderation.confirm.${action}`)}
        </Button>
        <Button variant="secondary" disabled={saving} onClick={onCancel}>
          {t('moderation.cancel')}
        </Button>
      </div>
    </form>
  )
}
