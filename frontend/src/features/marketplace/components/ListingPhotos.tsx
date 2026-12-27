import { useTranslation } from 'react-i18next'
import { StoredPhoto } from '../../../components/files'
import styles from './ListingPhotos.module.css'

type ListingPhotosProps = {
  crop: string
  /** For buyers: the links the server sent, which work for a few minutes */
  urls?: readonly string[]
  /** For the farmer's own listing: the IDs of the saved photos */
  fileIds?: readonly number[]
}

/** The photos of a listing, the first one first (ATC-055). Nothing when there are none. */
export function ListingPhotos({ crop, urls = [], fileIds = [] }: Readonly<ListingPhotosProps>) {
  const { t } = useTranslation('marketplace')
  if (urls.length === 0 && fileIds.length === 0) return null

  const alt = (index: number) => t('photos.alt', { number: index + 1, crop })
  return (
    <ul className={styles.photos}>
      {urls.map((url, index) => (
        <li key={url}>
          <img src={url} alt={alt(index)} className={styles.photo} loading="lazy" />
        </li>
      ))}
      {fileIds.map((fileId, index) => (
        <li key={fileId}>
          <StoredPhoto fileId={fileId} alt={alt(index)} />
        </li>
      ))}
    </ul>
  )
}
