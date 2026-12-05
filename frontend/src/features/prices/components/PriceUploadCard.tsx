import { zodResolver } from '@hookform/resolvers/zod'
import { useMemo } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, Input, Select } from '../../../components/ui'
import { todayInSriLanka } from '../../../lib/format'
import { useUploadPriceFile } from '../api/mutations'
import { priceUploadSchema, type PriceUploadValues } from '../schemas/adminPriceSchemas'
import { errorText, type Option } from './adminPriceOptions'
import styles from './AdminPriceForm.module.css'
import { ImportResult } from './ImportResult'

/** The first line a price file must have (the server checks the same). */
export const FILE_HEADER = 'crop,variety,market,price_type,unit,price_min,price_max,price_avg'

type PriceUploadCardProps = {
  sources: Option[]
  /** The lists are still loading or failed: the form waits */
  listsUnavailable: boolean
}

/**
 * Upload of a verified price report as a CSV file (ATC-051). Good lines are saved and every
 * other line is listed with its line number and problem, so the admin fixes only those.
 */
export function PriceUploadCard({ sources, listsUnavailable }: Readonly<PriceUploadCardProps>) {
  const { t } = useTranslation('prices')
  const today = todayInSriLanka()
  const schema = useMemo(() => priceUploadSchema(today), [today])
  const upload = useUploadPriceFile()
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<PriceUploadValues>({
    resolver: zodResolver(schema),
    defaultValues: { sourceCode: '', reportDate: today },
  })

  const onSubmit = handleSubmit(({ file, sourceCode, reportDate }) => {
    upload.mutate({ file: file[0], sourceCode, reportDate })
  })

  return (
    <Card title={t('admin.upload.title')} className={styles.card}>
      <p className={styles.intro}>{t('admin.upload.intro')}</p>
      <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
        <div className={styles.fields}>
          <Select
            label={t('admin.field.source')}
            disabled={listsUnavailable}
            error={errorText(t, errors.sourceCode?.message)}
            {...register('sourceCode')}
          >
            <option value="">{t('admin.field.choose')}</option>
            {sources.map((source) => (
              <option key={source.value} value={source.value}>
                {source.label}
              </option>
            ))}
          </Select>
          <Input
            type="date"
            label={t('admin.field.reportDate')}
            hint={t('admin.field.reportDateHint')}
            max={today}
            error={errorText(t, errors.reportDate?.message)}
            {...register('reportDate')}
          />
          <div className={styles.wide}>
            <Input
              type="file"
              accept=".csv,text/csv"
              label={t('admin.upload.file')}
              hint={t('admin.upload.fileHint')}
              error={errorText(t, errors.file?.message)}
              {...register('file')}
            />
            <code className={styles.columns}>{FILE_HEADER}</code>
          </div>
        </div>
        <Button
          type="submit"
          withIcon
          className={styles.submit}
          disabled={listsUnavailable || upload.isPending}
        >
          {upload.isPending ? t('admin.upload.sending') : t('admin.upload.submit')}
        </Button>
      </form>
      {upload.isError && <UploadError error={upload.error} />}
      {upload.isSuccess && <ImportResult result={upload.data} />}
    </Card>
  )
}

/** Why the whole upload failed: no access, a file the server cannot read, or no connection. */
function UploadError({ error }: Readonly<{ error: Error }>) {
  const { t } = useTranslation('prices')
  const status = error instanceof ApiError ? error.status : 0
  if (status === 401 || status === 403) {
    return (
      <Alert tone="error" title={t('admin.state.noAccessTitle')}>
        {t('admin.state.noAccessText')}
      </Alert>
    )
  }
  if (status === 400) {
    return (
      <Alert tone="error" title={t('admin.upload.fileErrorTitle')}>
        {t('admin.upload.fileErrorText')}
      </Alert>
    )
  }
  return (
    <Alert tone="error" title={t('admin.state.sendErrorTitle')}>
      {t('admin.state.sendErrorText')}
    </Alert>
  )
}
