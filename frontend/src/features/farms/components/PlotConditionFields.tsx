import type { FieldErrors, UseFormRegister } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Select } from '../../../components/ui'
import type { PlotFormValues } from '../schemas/farmSchemas'
import { errorText } from './farmText'
import styles from './FarmForms.module.css'
import { IRRIGATION, SOIL_TYPES, WATER_SOURCES } from './plotConditions'

type PlotConditionFieldsProps = {
  register: UseFormRegister<PlotFormValues>
  errors: FieldErrors<PlotFormValues>
}

/**
 * The soil, how the plot is watered and where the water comes from (ATC-014). All optional, so
 * each list starts with "Not sure".
 */
export function PlotConditionFields({ register, errors }: Readonly<PlotConditionFieldsProps>) {
  const { t } = useTranslation('farms')

  return (
    <fieldset className={styles.group}>
      <legend className={styles.legend}>{t('plotForm.conditions')}</legend>
      <p className={styles.groupHint}>{t('plotForm.conditionsHint')}</p>
      <div className={styles.fields}>
        <Select
          label={t('plotForm.soilType')}
          error={errorText(t, errors.soilType?.message)}
          {...register('soilType')}
        >
          <option value="">{t('plotForm.notSure')}</option>
          {SOIL_TYPES.map((code) => (
            <option key={code} value={code}>
              {t(`soilType.${code}`)}
            </option>
          ))}
        </Select>
        <Select
          label={t('plotForm.irrigation')}
          error={errorText(t, errors.irrigation?.message)}
          {...register('irrigation')}
        >
          <option value="">{t('plotForm.notSure')}</option>
          {IRRIGATION.map((code) => (
            <option key={code} value={code}>
              {t(`irrigation.${code}`)}
            </option>
          ))}
        </Select>
        <Select
          label={t('plotForm.waterSource')}
          error={errorText(t, errors.waterSource?.message)}
          {...register('waterSource')}
        >
          <option value="">{t('plotForm.notSure')}</option>
          {WATER_SOURCES.map((code) => (
            <option key={code} value={code}>
              {t(`waterSource.${code}`)}
            </option>
          ))}
        </Select>
      </div>
    </fieldset>
  )
}
