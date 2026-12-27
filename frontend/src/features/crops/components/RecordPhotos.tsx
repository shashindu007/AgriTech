import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { StoredPhoto } from '../../../components/files'
import { Alert, Button } from '../../../components/ui'
import { useAddPhoto, useRemovePhoto } from '../api/mutations'
import { useRecordPhotos, type RecordPhoto } from '../api/queries'
import { PhotoForm } from './PhotoForm'
import styles from './RecordPhotos.module.css'

/** The same limit as on the server (RecordPhotoService) */
const MAX_PHOTOS = 3

type RecordPhotosProps = {
  cycleId: number
  /** The work or harvest the photos are of; empty for the crop itself */
  record: { activityId?: number; harvestId?: number }
  /** What the photos are of, for people who cannot see them */
  name: string
  /** The photos of a finished crop can only be looked at */
  active: boolean
}

/** The photos of one crop record, with a form to add more to an active crop (ATC-023). */
export function RecordPhotos({ cycleId, record, name, active }: Readonly<RecordPhotosProps>) {
  const { t } = useTranslation('crops')
  const photos = useRecordPhotos(cycleId)
  const add = useAddPhoto(cycleId)
  const remove = useRemovePhoto(cycleId)
  const [step, setStep] = useState<'add' | { removing: number | undefined }>()

  // While loading, or after a problem that PhotosLoadError shows
  if (!photos.data) return null
  const mine = photos.data.filter(
    (photo) =>
      (photo.activityId ?? undefined) === record.activityId &&
      (photo.harvestId ?? undefined) === record.harvestId,
  )
  if (mine.length === 0 && !active) return null

  const open = (next: typeof step) => {
    // The message of the last change is not about this one
    add.reset()
    remove.reset()
    setStep(next)
  }
  const close = () => setStep(undefined)
  const pending = add.isPending || remove.isPending
  const problem = add.error ?? remove.error

  const buttons = (photo: RecordPhoto, number: number) => {
    if (typeof step === 'object' && step.removing === photo.id) {
      const label = t('photo.removeFor', { number, name })
      return (
        <div role="group" aria-label={label} className={styles.confirm}>
          <p>{t('photo.confirm')}</p>
          <Button disabled={pending} onClick={() => remove.mutate(photo, { onSettled: close })}>
            {t('photo.confirmYes')}
          </Button>
          <Button variant="secondary" disabled={pending} onClick={close}>
            {t('photo.confirmNo')}
          </Button>
        </div>
      )
    }
    return (
      <Button
        variant="secondary"
        disabled={pending}
        aria-label={t('photo.removeFor', { number, name })}
        onClick={() => open({ removing: photo.id })}
      >
        {t('photo.remove')}
      </Button>
    )
  }

  return (
    <div className={styles.photos}>
      {mine.length > 0 && (
        <ul className={styles.list}>
          {mine.map((photo, index) => (
            <li key={photo.id}>
              <StoredPhoto
                fileId={photo.fileId ?? 0}
                alt={t('photo.alt', { number: index + 1, name })}
              />
              {photo.caption && <p className={styles.caption}>{photo.caption}</p>}
              {/* The form to add a photo has its own buttons */}
              {active && step !== 'add' && buttons(photo, index + 1)}
            </li>
          ))}
        </ul>
      )}
      {problem && <Alert tone="error">{t(`photo.${problemOf(problem)}`)}</Alert>}
      {add.isSuccess && <p role="status">{t('photo.saved')}</p>}
      {remove.isSuccess && <p role="status">{t('photo.removed')}</p>}
      {active && step === 'add' && (
        <PhotoForm
          pending={pending}
          onSave={(photo) => add.mutate({ ...photo, ...record }, { onSuccess: close })}
          onCancel={() => open(undefined)}
        />
      )}
      {active && step === undefined && mine.length < MAX_PHOTOS && (
        <Button
          variant="secondary"
          className={styles.add}
          aria-label={t('photo.addFor', { name })}
          onClick={() => open('add')}
        >
          {t('photo.add')}
        </Button>
      )}
    </div>
  )
}

/** One message for all records of a panel, because their photos load together. */
export function PhotosLoadError({ cycleId }: Readonly<{ cycleId: number }>) {
  const { t } = useTranslation('crops')
  const photos = useRecordPhotos(cycleId)
  if (!photos.isError) return null
  return (
    <Alert tone="error">
      <p>{t('photo.loadError')}</p>
      <Button variant="secondary" onClick={() => void photos.refetch()}>
        {t('photo.retry')}
      </Button>
    </Alert>
  )
}

function problemOf(error: unknown): 'changed' | 'gone' | 'saveFailed' {
  if (error instanceof ApiError && error.status === 409) return 'changed'
  return error instanceof ApiError && error.status === 404 ? 'gone' : 'saveFailed'
}
