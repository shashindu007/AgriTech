import type { UseFormRegisterReturn } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Input, Select } from '../../../components/ui'
import { DELIVERY_OPTIONS, type ListingOptionValues } from '../schemas/listingSchemas'

type ListingOptionFieldsProps = {
  /** Name of the unit of the listing; empty until the farmer has chosen the harvest or unit */
  unit?: string
  /** Connects a field to the form around it, with its error message */
  field: (name: keyof ListingOptionValues) => UseFormRegisterReturn & { error?: string }
}

/**
 * The fields a farmer may leave empty: asking price, smallest quantity, and pickup or delivery
 * (ATC-055). The three listing forms share them.
 */
export function ListingOptionFields({ unit, field }: Readonly<ListingOptionFieldsProps>) {
  const { t } = useTranslation('marketplace')
  return (
    <>
      <Input
        inputMode="decimal"
        autoComplete="off"
        label={unit ? t('options.askingPriceFor', { unit }) : t('options.askingPrice')}
        hint={t('options.askingPriceHint')}
        {...field('askingPricePerUnit')}
      />
      <Input
        inputMode="decimal"
        autoComplete="off"
        label={unit ? t('options.minimumIn', { unit }) : t('options.minimum')}
        hint={t('options.minimumHint')}
        {...field('minOrderQuantity')}
      />
      <Select label={t('options.delivery')} {...field('deliveryOption')}>
        <option value="">{t('options.notChosen')}</option>
        {DELIVERY_OPTIONS.map((option) => (
          <option key={option} value={option}>
            {t(`options.${option}`)}
          </option>
        ))}
      </Select>
    </>
  )
}
