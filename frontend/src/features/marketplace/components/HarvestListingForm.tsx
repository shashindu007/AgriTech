import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Input, Select } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { NewListing } from '../api/mutations'
import type { HarvestStock } from '../api/queries'
import {
  harvestListingSchema,
  NO_OPTIONS,
  optionsToSend,
  type HarvestListingValues,
  type ListingErrorKey,
} from '../schemas/listingSchemas'
import styles from './ListingForm.module.css'
import { ListingFormButtons } from './ListingFormButtons'
import { ListingOptionFields } from './ListingOptionFields'

type HarvestListingFormProps = {
  harvests: readonly HarvestStock[]
  onSave: (listing: NewListing) => void
  onCancel: () => void
  pending: boolean
  /** Ids of the units that are counted, such as pieces: only whole numbers fit */
  countUnits: readonly string[]
}

/**
 * A listing from a recorded harvest (ATC-054). The crop, variety, grade, unit and date come from
 * the harvest, so the farmer only enters how much of it to list.
 */
export function HarvestListingForm({
  harvests,
  onSave,
  onCancel,
  pending,
  countUnits,
}: Readonly<HarvestListingFormProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const language = i18n.language
  const available = new Map(harvests.map((row) => [String(row.harvestId), row.available ?? 0]))
  const counted = harvests
    .filter((row) => countUnits.includes(String(row.unitId)))
    .map((row) => String(row.harvestId))
  const {
    control,
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<HarvestListingValues>({
    resolver: zodResolver(harvestListingSchema(available, counted)),
    defaultValues: { harvestId: '', quantity: '', ...NO_OPTIONS },
  })
  const harvestId = useWatch({ control, name: 'harvestId' })
  const chosen = harvests.find((row) => String(row.harvestId) === harvestId)

  const field = (name: keyof HarvestListingValues) => {
    const message = errors[name]?.message
    return {
      error: message ? t(`errors.${message as ListingErrorKey}`) : undefined,
      ...register(name),
    }
  }

  /** "Beans · Fri 18 Dec · Green · Grade A": the date is early, so a phone does not cut it off */
  const describe = (row: HarvestStock) =>
    [
      nameIn(row.crop, language),
      formatReportDate(row.harvestDate ?? ''),
      nameIn(row.variety, language),
      row.gradeCode && t('listing.gradeCode', { code: row.gradeCode }),
    ]
      .filter(Boolean)
      .join(' · ')

  const save = (values: HarvestListingValues) =>
    onSave({
      listingKind: 'HARVESTED',
      harvestId: Number(values.harvestId),
      quantity: Number(values.quantity),
      ...optionsToSend(values),
    })

  return (
    <form className={styles.form} onSubmit={(event) => void handleSubmit(save)(event)} noValidate>
      <div className={styles.fields}>
        <Select label={t('listing.harvest')} {...field('harvestId')}>
          <option value="">{t('select.choose', { ns: 'common' })}</option>
          {harvests.map((row) => (
            <option key={row.harvestId} value={String(row.harvestId)}>
              {describe(row)}
            </option>
          ))}
        </Select>
        <Input
          inputMode="decimal"
          label={
            chosen
              ? t('listing.quantityIn', { unit: nameIn(chosen.unit, language) })
              : t('listing.quantity')
          }
          hint={
            chosen &&
            t('listing.available', {
              amount: `${formatQuantity(chosen.available ?? 0)} ${nameIn(chosen.unit, language)}`,
            })
          }
          {...field('quantity')}
        />
        <ListingOptionFields unit={nameIn(chosen?.unit, language)} field={field} />
      </div>
      <ListingFormButtons pending={pending} onCancel={onCancel} />
    </form>
  )
}
