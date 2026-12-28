import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { FileUpload } from '../../../components/files'
import { useActiveUnits } from '../../../components/form'
import { Alert, Input } from '../../../components/ui'
import { todayInSriLanka } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import { useUpdateListing } from '../api/mutations'
import type { Listing } from '../api/queries'
import {
  editListingSchema,
  optionsToSend,
  type EditListingValues,
  type ListingErrorKey,
} from '../schemas/listingSchemas'
import styles from './ListingForm.module.css'
import { ListingFormButtons } from './ListingFormButtons'
import { ListingOptionFields } from './ListingOptionFields'
import { soldQuantity } from './soldQuantity'

type ListingEditFormProps = { listing: Listing; onDone: () => void }

/**
 * Changes the quantity of a listing, what the farmer may add (ATC-055), and the ready date of planned
 * produce (ATC-056). The rest comes from the harvest or crop, so it cannot be changed here.
 */
export function ListingEditForm({ listing, onDone }: Readonly<ListingEditFormProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const planned = listing.listingKind === 'PLANNED'
  const today = todayInSriLanka()
  // The version the farmer opened. The list may load again while the form is open, and a newer
  // version must not hide that somebody else changed the listing.
  const [version] = useState(listing.version ?? 0)
  const [photoIds, setPhotoIds] = useState(listing.photoIds ?? [])
  const [uploading, setUploading] = useState(false)
  const units = useActiveUnits()
  const counted = units.data?.find((unit) => unit.id === listing.unitId)?.kind === 'COUNT'
  const sold = soldQuantity(listing)
  const soldText = `${formatQuantity(sold)} ${nameIn(listing.unit, i18n.language)}`
  const save = useUpdateListing(listing.id ?? 0)
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<EditListingValues>({
    resolver: zodResolver(editListingSchema(planned ? today : null, counted, sold)),
    defaultValues: {
      quantity: String(listing.quantityTotal ?? ''),
      readyDate: listing.readyDate ?? '',
      askingPricePerUnit: String(listing.askingPricePerUnit ?? ''),
      minOrderQuantity: String(listing.minOrderQuantity ?? ''),
      deliveryOption: listing.deliveryOption ?? '',
    },
  })

  const field = (name: keyof EditListingValues) => {
    const message = errors[name]?.message
    return {
      error: message ? t(`errors.${message as ListingErrorKey}`, { sold: soldText }) : undefined,
      ...register(name),
    }
  }

  const problemKey = () => {
    const status = save.error instanceof ApiError ? save.error.status : 0
    if (status === 400) return 'checkFields'
    if (status === 404) return 'listingNotFound'
    if (save.error instanceof ApiError && save.error.code === 'PLOT_REMOVED') return 'plotRemoved'
    // The server also answers 409 when too little of the harvest is left
    if (status === 409) return planned ? 'changed' : 'changedOrNotEnough'
    return 'saveFailed'
  }

  const onSubmit = handleSubmit((values) =>
    save.mutate(
      {
        quantity: Number(values.quantity),
        readyDate: planned ? values.readyDate : null,
        ...optionsToSend(values),
        photoIds,
        version,
      },
      { onSuccess: onDone },
    ),
  )

  return (
    <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
      <div className={styles.fields}>
        <Input
          inputMode="decimal"
          label={t(planned ? 'listing.expectedQuantityIn' : 'listing.quantityIn', {
            unit: nameIn(listing.unit, i18n.language),
          })}
          hint={sold > 0 ? t('listing.alreadySold', { sold: soldText }) : undefined}
          {...field('quantity')}
        />
        {planned && (
          <Input type="date" min={today} label={t('listing.readyDate')} {...field('readyDate')} />
        )}
        <ListingOptionFields unit={nameIn(listing.unit, i18n.language)} field={field} />
      </div>
      <FileUpload
        label={t('photos.label')}
        purpose="LISTING_PHOTO"
        value={photoIds}
        onChange={setPhotoIds}
        onUploadingChange={setUploading}
        max={3}
      />
      {save.isError && <Alert tone="error">{t(`problem.${problemKey()}`)}</Alert>}
      <ListingFormButtons
        pending={save.isPending}
        uploading={uploading}
        onCancel={onDone}
        saveLabel={t('change.saveEdit')}
      />
    </form>
  )
}
