import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button, Select, Textarea } from '../../../components/ui'
import { useSendReport } from '../api/reports'
import {
  REPORT_DETAILS_MAX,
  REPORT_REASONS,
  REPORT_SUBJECTS,
  reportSchema,
  type ReportErrorKey,
  type ReportValues,
} from '../schemas/reportSchema'
import formStyles from './ListingForm.module.css'
import styles from './ReportForm.module.css'

type ReportFormProps = { listingId: number; onSent: () => void; onCancel: () => void }

/**
 * Reports a listing, or who sells it, with a reason (ATC-062). The user does not know who the seller
 * is: the server finds them from the listing.
 */
export function ReportForm({ listingId, onSent, onCancel }: Readonly<ReportFormProps>) {
  const { t } = useTranslation('marketplace')
  const send = useSendReport()
  const {
    control,
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<ReportValues>({
    resolver: zodResolver(reportSchema),
    // No reason is chosen at the start
    defaultValues: { subject: 'LISTING', details: '' },
  })
  const explain = useWatch({ control, name: 'reason' }) === 'OTHER'

  const field = (name: keyof ReportValues) => {
    const key = errors[name]?.message as ReportErrorKey | undefined
    return {
      error: key ? t(`reportForm.error.${key}`, { max: REPORT_DETAILS_MAX }) : undefined,
      ...register(name),
    }
  }

  const problemKey = () => {
    const { status = 0, code } = send.error instanceof ApiError ? send.error : {}
    if (status === 400) return 'checkFields'
    if (status === 401 || status === 403) return 'noAccess'
    if (status === 404) return 'notActive'
    if (code === 'REPORT_EXISTS') return 'exists'
    return status === 409 ? 'own' : 'sendFailed'
  }

  const onSubmit = handleSubmit((values) =>
    send.mutate({ listingId, ...values, details: values.details || null }, { onSuccess: onSent }),
  )

  return (
    <form className={formStyles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
      <h4 className={styles.title}>{t('reportForm.title')}</h4>
      <p className={formStyles.note}>{t('reportForm.intro')}</p>
      <div className={formStyles.fields}>
        <Select autoFocus label={t('reportForm.subject')} {...field('subject')}>
          {REPORT_SUBJECTS.map((subject) => (
            <option key={subject} value={subject}>
              {t(`reportForm.${subject}`)}
            </option>
          ))}
        </Select>
        <Select label={t('reportForm.reason')} {...field('reason')}>
          <option value="">{t('select.choose', { ns: 'common' })}</option>
          {REPORT_REASONS.map((reason) => (
            <option key={reason} value={reason}>
              {t(`reportForm.${reason}`)}
            </option>
          ))}
        </Select>
      </div>
      <Textarea
        rows={3}
        label={t(explain ? 'reportForm.detailsNeeded' : 'reportForm.details')}
        hint={t('reportForm.detailsHint')}
        {...field('details')}
      />
      {send.isError && <Alert tone="error">{t(`reportForm.problem.${problemKey()}`)}</Alert>}
      <div className={formStyles.buttons}>
        <Button type="submit" disabled={send.isPending}>
          {send.isPending ? t('reportForm.sending') : t('reportForm.send')}
        </Button>
        <Button variant="secondary" onClick={onCancel} disabled={send.isPending}>
          {t('reportForm.cancel')}
        </Button>
      </div>
    </form>
  )
}
