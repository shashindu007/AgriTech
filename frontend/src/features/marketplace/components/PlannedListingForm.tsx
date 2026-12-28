import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { FileUpload } from '../../../components/files'
import { UnitSelect, useActiveUnits } from '../../../components/form'
import { Input, Select } from '../../../components/ui'
import { todayInSriLanka } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import type { NewListing } from '../api/mutations'
import type { GrowingCrop } from '../api/queries'
import {
  NO_OPTIONS,
  optionsToSend,
  plannedListingSchema,
  type ListingErrorKey,
  type PlannedListingValues,
} from '../schemas/listingSchemas'
import styles from './ListingForm.module.css'
import { ListingFormButtons } from './ListingFormButtons'
import { ListingOptionFields } from './ListingOptionFields'

type PlannedListingFormProps = {
  crops: readonly GrowingCrop[]
  onSave: (listing: NewListing) => void
  onCancel: () => void
  pending: boolean
  /** Ids of the units that are counted, such as pieces: only whole numbers fit */
  countUnits: readonly string[]
}

/** A listing of a crop that is still growing, marked as expected (ATC-054). */
export function PlannedListingForm({
  crops,
  onSave,
  onCancel,
  pending,
  countUnits,
}: Readonly<PlannedListingFormProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const language = i18n.language
  const today = todayInSriLanka()
  const [photoIds, setPhotoIds] = useState<number[]>([])
  const [uploading, setUploading] = useState(false)
  const {
    control,
    register,
    handleSubmit,
    setValue,
    formState: { errors },
  } = useForm<PlannedListingValues>({
    resolver: zodResolver(plannedListingSchema(today, countUnits)),
    defaultValues: { cropCycleId: '', quantity: '', unitId: '', readyDate: '', ...NO_OPTIONS },
  })

  const field = (name: keyof PlannedListingValues) => {
    const message = errors[name]?.message
    return {
      error: message ? t(`errors.${message as ListingErrorKey}`) : undefined,
      ...register(name),
    }
  }
  const cropField = field('cropCycleId')
  const unitId = useWatch({ control, name: 'unitId' })
  const unit = useActiveUnits().data?.find((row) => String(row.id) === unitId)

  /** Starts with the farmer's own plan for the crop, which can be changed */
  const fillFromPlan = (cropCycleId: string) => {
    const crop = crops.find((row) => String(row.cropCycleId) === cropCycleId)
    const text = (value: unknown) => (value == null ? '' : String(value))
    setValue('quantity', text(crop?.plannedQuantity))
    setValue('unitId', text(crop?.plannedUnitId))
    setValue('readyDate', text(crop?.expectedHarvestDate))
  }

  const save = (values: PlannedListingValues) =>
    onSave({
      listingKind: 'PLANNED',
      cropCycleId: Number(values.cropCycleId),
      quantity: Number(values.quantity),
      unitId: Number(values.unitId),
      readyDate: values.readyDate,
      ...optionsToSend(values),
      photoIds,
    })

  return (
    <form className={styles.form} onSubmit={(event) => void handleSubmit(save)(event)} noValidate>
      <p className={styles.note}>{t('listing.plannedNote')}</p>
      <div className={styles.fields}>
        <Select
          label={t('listing.crop')}
          {...cropField}
          onChange={(event) => {
            fillFromPlan(event.target.value)
            void cropField.onChange(event)
          }}
        >
          <option value="">{t('select.choose', { ns: 'common' })}</option>
          {crops.map((row) => (
            <option key={row.cropCycleId} value={String(row.cropCycleId)}>
              {[nameIn(row.crop, language), nameIn(row.variety, language), row.plotName]
                .filter(Boolean)
                .join(' · ')}
            </option>
          ))}
        </Select>
        <Input type="date" min={today} label={t('listing.readyDate')} {...field('readyDate')} />
        <Input inputMode="decimal" label={t('listing.expectedQuantity')} {...field('quantity')} />
        <UnitSelect kind={['WEIGHT', 'COUNT']} label={t('listing.unit')} {...field('unitId')} />
        <ListingOptionFields unit={nameIn(unit, language)} field={field} />
      </div>
      <FileUpload
        label={t('photos.label')}
        purpose="LISTING_PHOTO"
        value={photoIds}
        onChange={setPhotoIds}
        onUploadingChange={setUploading}
        max={3}
      />
      <ListingFormButtons pending={pending} uploading={uploading} onCancel={onCancel} />
    </form>
  )
}
