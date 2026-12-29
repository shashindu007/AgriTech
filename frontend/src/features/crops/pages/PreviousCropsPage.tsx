import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, EmptyState, PageHeader, Select } from '../../../components/ui'
import { readId } from '../../../lib/addressValues'
import { nameIn, sortByName } from '../../../lib/names'
import { useCropHistory, type PreviousCrop } from '../api/queries'
import { CropCycleCard } from '../components/CropCycleCard'
import styles from './PreviousCropsPage.module.css'

/** The crops by the year they were planted, in the order of the list. */
function byYear(crops: readonly PreviousCrop[]): [string, PreviousCrop[]][] {
  const years = new Map<string, PreviousCrop[]>()
  for (const crop of crops) {
    const year = (crop.plantingDate ?? '').slice(0, 4)
    years.set(year, [...(years.get(year) ?? []), crop])
  }
  return [...years]
}

/**
 * Previous crops (ATC-025): the farmer's finished crops and the crops of plots they removed, with
 * all their records. Nothing here can be changed. The chosen crop is in the page address, so it is
 * still chosen after a look at the timeline.
 */
export function PreviousCropsPage() {
  const { t, i18n } = useTranslation('crops')
  const [params, setParams] = useSearchParams()
  const history = useCropHistory()
  const failed = history.error
  const noAccess = failed instanceof ApiError && (failed.status === 401 || failed.status === 403)

  const list = (all: readonly PreviousCrop[]) => {
    if (all.length === 0) {
      return <EmptyState title={t('history.emptyTitle')} text={t('history.emptyText')} />
    }
    const names = new Map(all.map((cycle) => [cycle.cropId, { id: cycle.cropId, ...cycle.crop }]))
    const crops = sortByName([...names.values()], i18n.language)
    const asked = readId(params.get('crop'))
    const chosen = names.has(asked) ? asked : undefined
    const shown = chosen === undefined ? all : all.filter((cycle) => cycle.cropId === chosen)
    return (
      <>
        {crops.length > 1 && (
          <Select
            label={t('cycle.crop')}
            value={chosen ?? ''}
            onChange={({ target }) =>
              setParams(target.value ? { crop: target.value } : {}, { replace: true })
            }
          >
            <option value="">{t('history.allCrops')}</option>
            {crops.map((crop) => (
              <option key={crop.id} value={crop.id}>
                {nameIn(crop, i18n.language)}
              </option>
            ))}
          </Select>
        )}
        {byYear(shown).map(([year, cycles]) => (
          <section key={year} className={styles.year} aria-labelledby={`planted-${year}`}>
            <h2 id={`planted-${year}`} className={styles.title}>
              {t('history.planted', { year })}
            </h2>
            {cycles.map((cycle) => (
              <CropCycleCard key={cycle.id} cycle={cycle} headingLevel={3} />
            ))}
          </section>
        ))}
      </>
    )
  }

  const content = () => {
    if (noAccess) {
      return (
        <Alert tone="error" title={t('page.noAccessTitle')}>
          {t('page.noAccessText')}
        </Alert>
      )
    }
    return (
      <>
        {/* When only a reload fails, the crops stay, but the farmer knows they may be old */}
        {failed && (
          <Alert tone="error" title={t('history.loadErrorTitle')}>
            <p>{t('page.loadErrorText')}</p>
            <Button variant="secondary" onClick={() => void history.refetch()}>
              {t('page.retry')}
            </Button>
          </Alert>
        )}
        {history.data && list(history.data)}
        {!history.data && !failed && <p role="status">{t('history.loading')}</p>}
      </>
    )
  }

  return (
    <div className={styles.page}>
      <Link to="/farm/crops" className={styles.back}>
        {t('history.back')}
      </Link>
      <PageHeader title={t('history.title')} subtitle={t('history.intro')} />
      {content()}
    </div>
  )
}
