import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { deleteFile } from '../../../api/files'
import { FileUpload } from '../../../components/files'
import { Button, Input } from '../../../components/ui'
import styles from './CropRecordForms.module.css'

/** The same limit as on the server (AddPhotoRequest) */
const CAPTION_MAX = 200

type PhotoFormProps = {
  onSave: (photo: { fileId: number; caption: string | null }) => void
  onCancel: () => void
  pending: boolean
}

/** One photo with a caption (ATC-023). It can be saved only after the photo is uploaded. */
export function PhotoForm({ onSave, onCancel, pending }: Readonly<PhotoFormProps>) {
  const { t } = useTranslation('crops')
  const [fileIds, setFileIds] = useState<number[]>([])
  const [uploading, setUploading] = useState(false)
  const [caption, setCaption] = useState('')
  const fileId = fileIds.at(0)

  const cancel = () => {
    // Uploaded but not saved, so nobody needs it. If this fails, it only stays private on the
    // server; the server refuses when the photo was saved after all.
    if (fileId !== undefined) deleteFile(fileId).catch(() => undefined)
    onCancel()
  }

  return (
    <form
      className={styles.form}
      onSubmit={(event) => {
        event.preventDefault()
        // The Enter key also sends the form, also while the button is off
        if (fileId !== undefined && !pending) onSave({ fileId, caption: caption.trim() || null })
      }}
      noValidate
    >
      <FileUpload
        label={t('photo.choose')}
        purpose="CROP_PHOTO"
        value={fileIds}
        onChange={setFileIds}
        onUploadingChange={setUploading}
      />
      <Input
        label={t('photo.caption')}
        maxLength={CAPTION_MAX}
        value={caption}
        onChange={(event) => setCaption(event.target.value)}
      />
      <div className={styles.buttons}>
        <Button type="submit" disabled={pending || uploading || fileId === undefined}>
          {pending ? t('cycle.saving') : t('photo.save')}
        </Button>
        <Button variant="secondary" disabled={pending} onClick={cancel}>
          {t('photo.cancel')}
        </Button>
      </div>
    </form>
  )
}
