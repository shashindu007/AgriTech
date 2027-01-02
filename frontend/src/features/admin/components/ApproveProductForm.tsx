import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { useActiveCrops } from '../../../components/form'
import { Alert, Button, Input } from '../../../components/ui'
import { nameIn, sortByName } from '../../../lib/names'
import { approveProductSchema, type ApproveProductValues } from '../schemas/productSchema'
import styles from './Verification.module.css'

type ApproveProductFormProps = {
  saving: boolean
  /** Without crops nothing was checked, and farmers see no crops */
  onSubmit: (checked: { cropIds?: number[]; cropSource?: string }) => void
  onCancel: () => void
}

/** The second tap of an approval, with the crops the administrator checked (ATC-080). */
export function ApproveProductForm({
  saving,
  onSubmit,
  onCancel,
}: Readonly<ApproveProductFormProps>) {
  const { t, i18n } = useTranslation('admin')
  const crops = useActiveCrops()
  const {
    register,
    handleSubmit,
    control,
    formState: { errors },
  } = useForm<ApproveProductValues>({
    resolver: zodResolver(approveProductSchema),
    defaultValues: { cropIds: [], cropSource: '' },
  })
  const chosen = useWatch({ control, name: 'cropIds' })

  const submit = handleSubmit(({ cropIds, cropSource }) =>
    onSubmit(cropIds.length > 0 ? { cropIds: cropIds.map(Number), cropSource } : {}),
  )

  return (
    <form className={styles.step} noValidate onSubmit={(event) => void submit(event)}>
      {crops.isError && !crops.data && (
        <Alert tone="warning">{t('products.crops.loadError')}</Alert>
      )}
      {crops.data && crops.data.length > 0 && (
        <fieldset className={styles.crops}>
          <legend className={styles.question}>{t('products.crops.legend')}</legend>
          <p className={styles.text}>{t('products.crops.hint')}</p>
          <div className={styles.checks}>
            {sortByName(crops.data, i18n.language).map((crop) => (
              <label key={crop.id} className={styles.check}>
                <input type="checkbox" value={String(crop.id)} {...register('cropIds')} />
                {nameIn(crop, i18n.language)}
              </label>
            ))}
          </div>
          {chosen.length > 0 && (
            <Input
              label={t('products.crops.source')}
              hint={t('products.crops.sourceHint')}
              error={errors.cropSource && t('products.crops.sourceRequired')}
              maxLength={300}
              {...register('cropSource')}
            />
          )}
        </fieldset>
      )}
      <div className={styles.buttons}>
        <Button type="submit" disabled={saving}>
          {saving ? t('verification.saving') : t('products.approveYes')}
        </Button>
        <Button variant="secondary" disabled={saving} onClick={onCancel}>
          {t('verification.cancel')}
        </Button>
      </div>
    </form>
  )
}
