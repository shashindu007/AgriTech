import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { UnitSelect } from '../../../components/form'
import { Button, Input } from '../../../components/ui'
import { todayInSriLanka } from '../../../lib/format'
import type { CropErrorKey } from '../schemas/amounts'
import { fertilizerSchema, type FertilizerValues } from '../schemas/fertilizerSchemas'
import styles from './CropRecordForms.module.css'

type FertilizerFormProps = {
  onSave: (values: FertilizerValues) => void
  onClose: () => void
  pending: boolean
}

/**
 * Fertilizer used for a crop on a day, with an optional cost (ATC-019). The farmer enters what
 * was used: the form never suggests an amount.
 */
export function FertilizerForm({ onSave, onClose, pending }: Readonly<FertilizerFormProps>) {
  const { t } = useTranslation('crops')
  const today = todayInSriLanka()
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<FertilizerValues>({
    resolver: zodResolver(fertilizerSchema),
    defaultValues: {
      productName: '',
      quantity: '',
      unitId: '',
      applicationDate: today,
      costLkr: '',
    },
  })

  const field = (name: keyof FertilizerValues) => {
    const message = errors[name]?.message
    return {
      error: message ? t(`errors.${message as CropErrorKey}`) : undefined,
      ...register(name),
    }
  }

  return (
    <form className={styles.form} onSubmit={(event) => void handleSubmit(onSave)(event)} noValidate>
      <div className={styles.fields}>
        <Input
          label={t('fertilizer.product')}
          hint={t('fertilizer.productHint')}
          {...field('productName')}
        />
        <Input type="date" max={today} label={t('fertilizer.date')} {...field('applicationDate')} />
        <Input inputMode="decimal" label={t('fertilizer.quantity')} {...field('quantity')} />
        <UnitSelect kind={['WEIGHT', 'VOLUME']} label={t('fertilizer.unit')} {...field('unitId')} />
        <Input inputMode="decimal" label={t('fertilizer.cost')} {...field('costLkr')} />
      </div>
      <div className={styles.buttons}>
        <Button type="submit" disabled={pending}>
          {pending ? t('cycle.saving') : t('fertilizer.save')}
        </Button>
        <Button variant="secondary" onClick={onClose} disabled={pending}>
          {t('stage.close')}
        </Button>
      </div>
    </form>
  )
}
