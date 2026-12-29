import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import styles from './Files.module.css'

type PhotoProps = {
  src: string
  /** What the photo shows, for people who cannot see it */
  alt: string
  loading?: 'lazy'
}

/** A photo, or a short text when it cannot be loaded, instead of a broken picture (ATC-103). */
export function Photo({ src, alt, loading }: Readonly<PhotoProps>) {
  const { t } = useTranslation()
  // The address that failed, so a new link is tried again
  const [failedSrc, setFailedSrc] = useState<string>()

  if (failedSrc === src) {
    return (
      <span className={styles.placeholder} role="status">
        {t('upload.notShown')}
      </span>
    )
  }
  return (
    <img
      src={src}
      alt={alt}
      loading={loading}
      className={styles.photo}
      onError={() => setFailedSrc(src)}
    />
  )
}
