import { useEffect, useId, useRef, useState, type ChangeEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../api/client'
import {
  deleteFile,
  MAX_FILE_BYTES,
  PHOTO_TYPES,
  useUploadFile,
  type FilePurpose,
} from '../../api/files'
import { Button } from '../ui'
import { StoredPhoto } from './StoredPhoto'
import styles from './Files.module.css'

type UploadError = 'tooLarge' | 'wrongType' | 'unreadable' | 'tooMany' | 'unavailable' | 'failed'

const ERRORS: Record<string, UploadError> = {
  FILE_TOO_LARGE: 'tooLarge',
  FILE_TYPE_NOT_ALLOWED: 'wrongType',
  FILE_UNREADABLE: 'unreadable',
  TOO_MANY_REQUESTS: 'tooMany',
}

type FileUploadProps = {
  /** Always shown above the button, for example "Photos of the produce" */
  label: string
  hint?: string
  purpose: FilePurpose
  /** The IDs of the chosen files. Send them to the server with the form. */
  value: number[]
  onChange: (fileIds: number[]) => void
  /** Tells the form when an upload starts and ends. Turn off its save button while it is true. */
  onUploadingChange: (uploading: boolean) => void
  /** The most photos the form takes */
  max?: number
  /** A problem the form found, for example that a photo is needed */
  error?: string
}

/**
 * Uploads photos, one at a time, and shows each one with a button to remove it (ATC-101). A photo
 * is sent as soon as it is chosen, so the form itself only sends IDs.
 */
export function FileUpload({
  label,
  hint,
  purpose,
  value,
  onChange,
  onUploadingChange,
  max = 1,
  error,
}: Readonly<FileUploadProps>) {
  const { t } = useTranslation()
  const id = useId()
  const hintId = `${id}-hint`
  const errorId = `${id}-error`
  const input = useRef<HTMLInputElement>(null)
  const upload = useUploadFile(purpose)
  const [problem, setProblem] = useState<UploadError>()
  // The photos chosen just now, shown from the phone itself so they need no download
  const [previews, setPreviews] = useState<Record<number, string>>({})
  const openPreviews = useRef(new Set<string>())

  useEffect(() => {
    const open = openPreviews.current
    return () => open.forEach((url) => URL.revokeObjectURL(url))
  }, [])

  useEffect(() => {
    onUploadingChange(upload.isPending)
  }, [onUploadingChange, upload.isPending])

  const choose = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0]
    // So that choosing the same photo again after a problem is seen as a change
    event.target.value = ''
    if (!file) return
    const found = checkFile(file)
    setProblem(found)
    if (found) return
    upload.mutate(file, {
      onSuccess: (fileId) => {
        const url = URL.createObjectURL(file)
        openPreviews.current.add(url)
        setPreviews((known) => ({ ...known, [fileId]: url }))
        onChange([...value, fileId])
      },
      onError: (failure) => setProblem(uploadProblem(failure)),
    })
  }

  const remove = (fileId: number) => {
    setProblem(undefined)
    onChange(value.filter((other) => other !== fileId))
    if (previews[fileId]) {
      // Uploaded on this screen and not saved in a record yet, so nobody needs it. If this fails,
      // the photo only stays private on the server.
      deleteFile(fileId).catch(() => undefined)
    }
  }

  const message = problem ? t(`upload.${problem}`) : error
  return (
    <div
      className={styles.field}
      role="group"
      aria-labelledby={id}
      aria-describedby={message ? `${hintId} ${errorId}` : hintId}
    >
      <span id={id} className={styles.label}>
        {label}
      </span>
      <p id={hintId} className={styles.hint}>
        {hint ?? t('upload.hint')}
      </p>
      {value.length > 0 && (
        <ul className={styles.photos}>
          {value.map((fileId, index) => {
            const alt = t('upload.photo', { number: index + 1 })
            return (
              <li key={fileId} className={styles.item}>
                {previews[fileId] ? (
                  <img src={previews[fileId]} alt={alt} className={styles.photo} />
                ) : (
                  <StoredPhoto fileId={fileId} alt={alt} />
                )}
                <Button
                  variant="secondary"
                  onClick={() => remove(fileId)}
                  disabled={upload.isPending}
                  aria-label={t('upload.removePhoto', { number: index + 1 })}
                >
                  {t('upload.remove')}
                </Button>
              </li>
            )
          })}
        </ul>
      )}
      {/* The button below opens this input, for mouse, touch and keyboard */}
      <input
        ref={input}
        type="file"
        accept={PHOTO_TYPES.join(',')}
        className={styles.input}
        aria-label={label}
        tabIndex={-1}
        onChange={choose}
      />
      {value.length < max && (
        <Button
          variant="secondary"
          withIcon
          className={styles.choose}
          onClick={() => input.current?.click()}
          disabled={upload.isPending}
        >
          {upload.isPending ? t('upload.uploading') : t('upload.choose')}
        </Button>
      )}
      {upload.isPending && (
        <p role="status" className={styles.hint}>
          {t('upload.wait')}
        </p>
      )}
      {message && (
        <p id={errorId} role="alert" className={styles.error}>
          {message}
        </p>
      )}
    </div>
  )
}

/** What went wrong with an upload, so the message gives the right advice. */
function uploadProblem(failure: Error): UploadError {
  if (!(failure instanceof ApiError)) return 'failed'
  // The server or the photo storage does not work, so "check your internet" is wrong (ATC-103)
  return ERRORS[failure.code ?? ''] ?? (failure.status >= 500 ? 'unavailable' : 'failed')
}

/** Problems that need no upload to find. The server checks the real content again. */
function checkFile(file: File): UploadError | undefined {
  if (!PHOTO_TYPES.includes(file.type)) return 'wrongType'
  return file.size > MAX_FILE_BYTES ? 'tooLarge' : undefined
}
