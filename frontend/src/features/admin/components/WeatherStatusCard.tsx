import { useTranslation } from 'react-i18next'
import { useActiveDistricts } from '../../../components/form/masterDataQueries'
import { Badge, Card, Tile } from '../../../components/ui'
import { formatUpdatedAt } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { useForecastStatus, type DistrictForecastStatus } from '../api/dataStatusQueries'
import styles from './DataStatus.module.css'
import { ListState } from './ListState'

/** The problems first */
const ORDER = ['LATE', 'NO_DATA', 'OK'] as const

/**
 * The last forecast update of the districts where crops grow (ATC-094). Nothing refreshes the
 * others, so an old forecast there is no problem and they are only counted.
 */
export function WeatherStatusCard() {
  const { t, i18n } = useTranslation('admin')
  const status = useForecastStatus()
  const districts = useActiveDistricts()

  const nameOf = (id?: number) =>
    nameIn(
      districts.data?.find((district) => district.id === id),
      i18n.language,
    ) || t('dataStatus.weather.district', { id })

  const row = ({ districtId, fetchedAt, state, placesInUse = 0 }: DistrictForecastStatus) => (
    <li key={districtId}>
      <Tile className={styles.row}>
        <p className={styles.title}>
          {nameOf(districtId)}
          {state === 'OK' && <Badge tone="green">{t('dataStatus.upToDate')}</Badge>}
          {state === 'LATE' && <Badge tone="error">{t('dataStatus.weather.late')}</Badge>}
          {state === 'NO_DATA' && <Badge tone="error">{t('dataStatus.weather.noData')}</Badge>}
        </p>
        {fetchedAt && (
          <p className={styles.quiet}>
            {t('dataStatus.weather.updated')}{' '}
            <time dateTime={fetchedAt}>{formatUpdatedAt(fetchedAt)}</time>
          </p>
        )}
        {placesInUse > 1 && (
          <p className={styles.quiet}>{t('dataStatus.weather.places', { number: placesInUse })}</p>
        )}
      </Tile>
    </li>
  )

  return (
    <Card title={t('dataStatus.weather.title')}>
      <ListState query={status} empty={null}>
        {(all) => {
          const inUse = ORDER.flatMap((state) => all.filter((item) => item.state === state))
          const problem = inUse.some((item) => item.state !== 'OK')
          return (
            <div className={styles.list}>
              {problem && <p>{t('dataStatus.weather.lateHint')}</p>}
              {inUse.length > 0 ? (
                <ul className={styles.list}>{inUse.map(row)}</ul>
              ) : (
                <p>{t('dataStatus.weather.noneInUse')}</p>
              )}
              <p className={styles.quiet}>
                {t('dataStatus.weather.notInUse', { number: all.length - inUse.length })}
              </p>
            </div>
          )
        }}
      </ListState>
    </Card>
  )
}
