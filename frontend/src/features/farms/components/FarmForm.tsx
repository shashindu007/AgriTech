import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Alert, Button, Card, Input, Select } from '../../../components/ui'
import { markRefusedFields } from '../../../lib/refusedFields'
import { useSaveFarm } from '../api/mutations'
import type { Farm, FarmFormOptions } from '../api/queries'
import { farmSchema, type FarmFormValues } from '../schemas/farmSchemas'
import { errorText, saveProblem } from './farmText'
import styles from './FarmForms.module.css'

const FIELDS = ['name', 'districtId', 'village'] as const

type FarmFormProps = {
  /** The farm to change, or undefined for a new one */
  farm?: Farm
  lists: FarmFormOptions | undefined
  listsUnavailable: boolean
  onDone: () => void
}

/** Add a farm, or change its name, district and village (ATC-010). */
export function FarmForm({ farm, lists, listsUnavailable, onDone }: Readonly<FarmFormProps>) {
  const { t, i18n } = useTranslation('farms')
  const saveFarm = useSaveFarm()
  const [problem, setProblem] = useState<'notFound' | 'saveFailed'>()
  const {
    register,
    handleSubmit,
    setError,
    getFieldState,
    formState: { errors },
  } = useForm<FarmFormValues>({
    resolver: zodResolver(farmSchema),
    defaultValues: {
      name: farm?.name ?? '',
      districtId: farm?.districtId === undefined ? '' : String(farm.districtId),
      village: farm?.village ?? '',
    },
  })

  const onSubmit = handleSubmit((values) => {
    setProblem(undefined)
    saveFarm.mutate(
      {
        id: farm?.id,
        name: values.name.trim(),
        districtId: Number(values.districtId),
        village: values.village.trim() || null,
      },
      {
        onSuccess: onDone,
        onError: (error) => {
          const found = saveProblem(error)
          if (found.kind === 'nameTaken') {
            markRefusedFields({ setError, getFieldState }, ['name'], 'farmNameTaken')
          } else if (found.kind === 'fields') {
            const names = found.fields.map(
              (field) => FIELDS.find((known) => known === field) ?? 'name',
            )
            markRefusedFields({ setError, getFieldState }, names, 'serverInvalid')
          } else {
            setProblem(found.key)
          }
        },
      },
    )
  })

  const language = i18n.language
  // A deactivated district is not offered for a new choice, but the farm keeps its own
  const districts = (lists?.districts ?? [])
    .filter((district) => district.active !== false || district.id === farm?.districtId)
    .sort((a, b) =>
      ((language === 'si' && a.nameSi) || a.nameEn || '').localeCompare(
        (language === 'si' && b.nameSi) || b.nameEn || '',
        language,
      ),
    )

  return (
    <Card title={farm ? t('farmForm.editTitle') : t('farmForm.newTitle')} className={styles.card}>
      <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
        <div className={styles.fields}>
          <Input
            label={t('farmForm.name')}
            hint={t('farmForm.nameHint')}
            autoComplete="off"
            maxLength={100}
            error={errorText(t, errors.name?.message)}
            {...register('name')}
          />
          <Select
            label={t('farmForm.district')}
            disabled={listsUnavailable}
            error={errorText(t, errors.districtId?.message)}
            {...register('districtId')}
          >
            <option value="">{t('farmForm.choose')}</option>
            {districts.map((district) => (
              <option key={district.id} value={district.id}>
                {(language === 'si' && district.nameSi) || district.nameEn}
              </option>
            ))}
          </Select>
          <Input
            label={t('farmForm.village')}
            autoComplete="off"
            maxLength={100}
            error={errorText(t, errors.village?.message)}
            {...register('village')}
          />
        </div>
        {problem && <Alert tone="error">{t(`errors.${problem}`)}</Alert>}
        <div className={styles.buttons}>
          <Button type="submit" disabled={listsUnavailable || saveFarm.isPending}>
            {saveFarm.isPending ? t('farmForm.saving') : t('farmForm.save')}
          </Button>
          <Button variant="secondary" onClick={onDone} disabled={saveFarm.isPending}>
            {t('farmForm.cancel')}
          </Button>
        </div>
      </form>
    </Card>
  )
}
