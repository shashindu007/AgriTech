import { useTranslation } from 'react-i18next'
import { Button, CardSubheading, Tile } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import { useRecordPhotos, type CropCycle } from '../api/queries'
import styles from './RecordPanel.module.css'
import { PhotosLoadError, RecordPhotos } from './RecordPhotos'

type PhotoPanelProps = { cycle: CropCycle; onClose: () => void }

/** The photos of the crop itself, inside its card (ATC-023). */
export function PhotoPanel({ cycle, onClose }: Readonly<PhotoPanelProps>) {
  const { t, i18n } = useTranslation('crops')
  const id = cycle.id ?? 0
  const active = cycle.status === 'ACTIVE'
  const photos = useRecordPhotos(id)
  const none = photos.data?.every((photo) => photo.activityId != null || photo.harvestId != null)

  return (
    <Tile className={styles.panel}>
      <CardSubheading className={styles.title}>{t('photo.title')}</CardSubheading>
      <p>{t('photo.intro')}</p>
      {photos.isPending && <p role="status">{t('photo.loading')}</p>}
      <PhotosLoadError cycleId={id} />
      {none && <p>{t(active ? 'photo.empty' : 'photo.emptyFinished')}</p>}
      <RecordPhotos
        cycleId={id}
        record={{}}
        name={nameIn(cycle.crop, i18n.language)}
        active={active}
      />
      <Button variant="secondary" className={styles.start} onClick={onClose}>
        {t('stage.close')}
      </Button>
    </Tile>
  )
}
