import { zodResolver } from '@hookform/resolvers/zod'
import { useMemo } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { UnitSelect } from '../../../components/form'
import { Alert, Button, CardSubheading, Input, Select } from '../../../components/ui'
import { CROP_CATEGORIES, type Crop, type SaveCropRequest } from '../api/queries'
import { cropSchema, type CropFormValues } from '../schemas/masterListSchemas'
import styles from './MasterListForm.module.css'
import { saveErrorKind } from './saveError'

type CropFormProps = {
  title: string
  /** The crop to change; empty when adding a new one. */
  crop?: Crop
  onSave: (body: SaveCropRequest) => Promise<unknown>
  onCancel: () => void
}

/** Add or change a crop: three names, a category and an optional default unit. */
export function CropForm({ title, crop, onSave, onCancel }: CropFormProps) {
  const { t } = useTranslation('admin')
  const schema = useMemo(() => cropSchema(t), [t])
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<CropFormValues, unknown, SaveCropRequest>({
    resolver: zodResolver(schema),
    defaultValues: {
      nameEn: crop?.nameEn ?? '',
      nameSi: crop?.nameSi ?? '',
      nameTa: crop?.nameTa ?? '',
      category: crop?.category ?? '',
      defaultUnitId: crop?.defaultUnitId == null ? '' : String(crop.defaultUnitId),
    },
  })

  const submit = handleSubmit(async (body) => {
    try {
      await onSave(body)
    } catch (error) {
      const kind = saveErrorKind(error)
      if (kind === 'nameTaken') {
        setError('nameEn', { message: t('form.errors.cropTaken') }, { shouldFocus: true })
      } else if (kind === 'unitInactive') {
        setError('defaultUnitId', { message: t('form.errors.unitInactive') }, { shouldFocus: true })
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
        label={t('form.nameSi')}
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
      <Select
        label={t('crops.category')}
        error={errors.category?.message}
        {...register('category')}
      >
        <option value="">{t('form.errors.categoryRequired')}</option>
        {CROP_CATEGORIES.map((category) => (
          <option key={category} value={category}>
            {t(`categories.${category}`)}
          </option>
        ))}
      </Select>
      <UnitSelect
        label={t('crops.defaultUnit')}
        placeholder={t('crops.noUnit')}
        error={errors.defaultUnitId?.message}
        {...register('defaultUnitId')}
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
