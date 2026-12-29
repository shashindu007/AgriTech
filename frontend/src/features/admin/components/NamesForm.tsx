import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import type { z } from 'zod'
import { Alert, Button, CardSubheading, Input } from '../../../components/ui'
import type { NamesFormValues } from '../schemas/masterListSchemas'
import styles from './MasterListForm.module.css'
import { saveErrorKind } from './saveError'

/** What the form gives back: trimmed names, an empty optional name left out. */
export type SavedNames = { nameEn: string; nameSi?: string; nameTa?: string }

type NamesFormProps = {
  title: string
  /** varietySchema or listNamesSchema */
  schema: z.ZodType<SavedNames, NamesFormValues>
  defaultValues?: Partial<NamesFormValues>
  /** Varieties may have only an English name; districts and units need Sinhala too. */
  sinhalaOptional?: boolean
  /** Shown under the English name when the server says the name is taken (409). */
  takenMessage: string
  onSave: (names: SavedNames) => Promise<unknown>
  onCancel: () => void
}

/** Form for the three names of a variety, a district or a unit. */
export function NamesForm({
  title,
  schema,
  defaultValues,
  sinhalaOptional = false,
  takenMessage,
  onSave,
  onCancel,
}: NamesFormProps) {
  const { t } = useTranslation('admin')
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<NamesFormValues, unknown, SavedNames>({
    resolver: zodResolver(schema),
    defaultValues: { nameEn: '', nameSi: '', nameTa: '', ...defaultValues },
  })

  const submit = handleSubmit(async (names) => {
    try {
      await onSave(names)
    } catch (error) {
      if (saveErrorKind(error) === 'nameTaken') {
        setError('nameEn', { message: takenMessage }, { shouldFocus: true })
      } else {
        setError('root.server', { message: t('form.errors.saveFailed') })
      }
    }
  })

  return (
    <form className={styles.form} onSubmit={submit} noValidate aria-label={title}>
      <CardSubheading className={styles.title}>{title}</CardSubheading>
      <Input
        label={t('form.nameEn')}
        autoComplete="off"
        autoFocus
        error={errors.nameEn?.message}
        {...register('nameEn')}
      />
      <Input
        label={sinhalaOptional ? t('form.nameSiOptional') : t('form.nameSi')}
        lang="si"
        autoComplete="off"
        error={errors.nameSi?.message}
        {...register('nameSi')}
      />
      <Input
        label={t('form.nameTa')}
        lang="ta"
        autoComplete="off"
        error={errors.nameTa?.message}
        {...register('nameTa')}
      />
      {errors.root?.server && <Alert tone="error">{errors.root.server.message}</Alert>}
      <div className={styles.buttons}>
        <Button type="submit" disabled={isSubmitting}>
          {t('masterLists.save')}
        </Button>
        <Button variant="secondary" onClick={onCancel}>
          {t('masterLists.cancel')}
        </Button>
      </div>
    </form>
  )
}
