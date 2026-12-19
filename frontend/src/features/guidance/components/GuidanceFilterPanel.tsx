import { useTranslation } from 'react-i18next'
import { Button, Card, Chip, Select } from '../../../components/ui'
import { useGuidanceFilterOptions, type GuidanceFilters } from '../api/queries'
import { STAGES, TOPICS, type FilterName } from '../hooks/useGuidanceFilters'
import { districtName } from './districts'
import styles from './GuidanceFilterPanel.module.css'

type GuidanceFilterPanelProps = {
  filters: GuidanceFilters
  onChange: (name: FilterName, value: string) => void
  onClear: () => void
  hasFilters: boolean
}

/**
 * Browse guidance by crop, crop stage and topic (ATC-039), and by district (ATC-043). The district
 * list has only districts with guidance tagged for them. Topics are chips in the order of
 * the work on a farm; the selected chip is filled green. The list changes at once; there is no
 * "Apply" button. Crops come from the server and are only those with published guidance.
 */
export function GuidanceFilterPanel({
  filters,
  onChange,
  onClear,
  hasFilters,
}: Readonly<GuidanceFilterPanelProps>) {
  const { t, i18n } = useTranslation('guidance')
  const options = useGuidanceFilterOptions()
  const language = i18n.language

  // Sinhala name when the screen is in Sinhala and the name exists, otherwise English
  const crops = (options.data?.crops ?? [])
    .map((crop) => ({ id: crop.id, name: (language === 'si' && crop.nameSi) || crop.nameEn }))
    .sort((a, b) => (a.name ?? '').localeCompare(b.name ?? '', language))

  return (
    <Card className={styles.panel} aria-label={t('filters.label')}>
      <div className={styles.topics} role="group" aria-label={t('filters.topic')}>
        <Chip selected={filters.topic === undefined} onClick={() => onChange('topic', '')}>
          {t('filters.allTopics')}
        </Chip>
        {TOPICS.map((topic) => (
          <Chip
            key={topic}
            selected={filters.topic === topic}
            onClick={() => onChange('topic', filters.topic === topic ? '' : topic)}
          >
            {t(`topic.${topic}`)}
          </Chip>
        ))}
      </div>
      <div className={styles.fields}>
        <Select
          label={t('filters.crop')}
          value={filters.cropId ?? ''}
          disabled={options.isPending || options.isError}
          hint={options.isError ? t('filters.listsError') : undefined}
          onChange={(event) => onChange('cropId', event.target.value)}
        >
          <option value="">{t('filters.allCrops')}</option>
          {crops.map((crop) => (
            <option key={crop.id} value={crop.id}>
              {crop.name}
            </option>
          ))}
        </Select>
        <Select
          label={t('filters.district')}
          value={filters.districtId ?? ''}
          disabled={options.isPending || options.isError}
          hint={t('filters.districtHint')}
          onChange={(event) => onChange('districtId', event.target.value)}
        >
          <option value="">{t('filters.allDistricts')}</option>
          {(options.data?.districts ?? []).map((district) => (
            <option key={district.id} value={district.id}>
              {districtName(district, language)}
            </option>
          ))}
        </Select>
        <Select
          label={t('filters.stage')}
          value={filters.stage ?? ''}
          onChange={(event) => onChange('stage', event.target.value)}
        >
          <option value="">{t('filters.allStages')}</option>
          {STAGES.map((stage) => (
            <option key={stage} value={stage}>
              {t(`stage.${stage}`)}
            </option>
          ))}
        </Select>
      </div>
      {hasFilters && (
        <Button variant="secondary" className={styles.clear} onClick={onClear}>
          {t('filters.clear')}
        </Button>
      )}
    </Card>
  )
}
