import { useQuery } from '@tanstack/react-query'
import type { ComponentProps } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert, Button } from '../ui'
import type { MapView } from './MapView'
import styles from './MapView.module.css'

/**
 * MapView for pages that show it only sometimes: the map code (Leaflet, 45 KB) is downloaded when
 * the map appears, not with the page (ATC-104). When that fails, the form around it stays, and the
 * user can try again.
 */
export function LazyMapView(props: Readonly<ComponentProps<typeof MapView>>) {
  const { t } = useTranslation()
  const code = useQuery({
    queryKey: ['map code'],
    queryFn: () => import('./MapView'),
    staleTime: Infinity,
    retry: false,
    // Without internet it must fail and say so, not wait
    networkMode: 'always',
    structuralSharing: false,
  })

  if (code.data) return <code.data.MapView {...props} />
  // An empty box of the same size, so the form does not jump
  if (code.isFetching) return <div className={styles.map} />
  return (
    <Alert title={t('map.unavailableTitle')}>
      <p>{props.unavailableText ?? t('map.unavailableText')}</p>
      <Button variant="secondary" onClick={() => void code.refetch()}>
        {t('map.tryAgain')}
      </Button>
    </Alert>
  )
}
