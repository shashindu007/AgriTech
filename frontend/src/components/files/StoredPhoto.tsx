import { useTranslation } from 'react-i18next'
import { useFileLink } from '../../api/files'
import styles from './Files.module.css'
import { Photo } from './Photo'

type StoredPhotoProps = {
  fileId: number
  /** What the photo shows, for people who cannot see it */
  alt: string
}

/** Shows a saved photo of the signed-in user (administrators: of any user). */
export function StoredPhoto({ fileId, alt }: Readonly<StoredPhotoProps>) {
  const { t } = useTranslation()
  const link = useFileLink(fileId)

  if (link.data?.url) {
    return <Photo src={link.data.url} alt={alt} />
  }
  return (
    <span className={styles.placeholder} role="status">
      {link.isError ? t('upload.notShown') : t('upload.loading')}
    </span>
  )
}
