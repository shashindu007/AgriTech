import { useState } from 'react'
import { StoredPhoto } from '../../../components/files'
import styles from './Verification.module.css'

type EnlargeablePhotosProps = {
  label: string
  fileIds: readonly number[]
  /** What a photo shows, for people who cannot see it. The number starts at 1. */
  alt: (number: number) => string
}

/** Small photos of a user. A tap shows one over the whole width, to check the details. */
export function EnlargeablePhotos({ label, fileIds, alt }: Readonly<EnlargeablePhotosProps>) {
  const [large, setLarge] = useState<number | null>(null)

  return (
    <ul className={styles.photos} aria-label={label}>
      {fileIds.map((fileId, index) => (
        <li key={fileId} className={large === fileId ? styles.large : undefined}>
          <button
            type="button"
            className={styles.photoButton}
            aria-pressed={large === fileId}
            onClick={() => setLarge(large === fileId ? null : fileId)}
          >
            <StoredPhoto fileId={fileId} alt={alt(index + 1)} />
          </button>
        </li>
      ))}
    </ul>
  )
}
