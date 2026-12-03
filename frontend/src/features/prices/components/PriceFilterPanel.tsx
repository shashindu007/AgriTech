import { useTranslation } from 'react-i18next'
import { Button, Card, Input, Select } from '../../../components/ui'
import { usePriceFilterOptions, type PriceFilters } from '../api/queries'
import { PRICE_TYPES, type FilterName } from '../hooks/usePriceFilters'
import styles from './PriceFilterPanel.module.css'

type PriceFilterPanelProps = {
  filters: PriceFilters
  onChange: (name: FilterName, value: string) => void
  onClear: () => void
  hasFilters: boolean
  datesBackwards: boolean
}

/**
 * Filters above the price list (ATC-048): crop, market, price type and report dates. The
 * list changes as soon as a filter changes; there is no "Apply" button. Crops and markets
 * come from the server and are only the ones that have prices, so a choice never gives an
 * empty list.
 */
export function PriceFilterPanel({
  filters,
  onChange,
  onClear,
  hasFilters,
  datesBackwards,
}: Readonly<PriceFilterPanelProps>) {
  const { t, i18n } = useTranslation('prices')
  const options = usePriceFilterOptions()
  const language = i18n.language

  // Sinhala name when the screen is in Sinhala and the name exists, otherwise English (as in
  // PriceRow). Sorted in the screen's language, because the server sorts by the English name.
  const crops = (options.data?.crops ?? [])
    .map((crop) => ({ id: crop.id, name: (language === 'si' && crop.nameSi) || crop.nameEn }))
    .sort((a, b) => (a.name ?? '').localeCompare(b.name ?? '', language))
  const markets = options.data?.markets ?? []
  // Without the lists the two drop-downs would only offer "All", with no reason given. They stay
  // off and say why. TanStack Query tries again when the page opens again or the tab gets focus.
  const listsUnavailable = options.isPending || options.isError

  return (
    <Card className={styles.panel} aria-label={t('filters.label')}>
      <div className={styles.fields}>
        <Select
          label={t('filters.crop')}
          value={filters.cropId ?? ''}
          disabled={listsUnavailable}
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
          label={t('filters.market')}
          value={filters.marketId ?? ''}
          disabled={listsUnavailable}
          onChange={(event) => onChange('marketId', event.target.value)}
        >
          <option value="">{t('filters.allMarkets')}</option>
          {markets.map((market) => (
            <option key={market.id} value={market.id}>
              {market.name}
            </option>
          ))}
        </Select>
        <Select
          label={t('filters.priceType')}
          value={filters.priceType ?? ''}
          onChange={(event) => onChange('priceType', event.target.value)}
        >
          <option value="">{t('filters.allPriceTypes')}</option>
          {PRICE_TYPES.map((type) => (
            <option key={type} value={type}>
              {t(`priceType.${type}`)}
            </option>
          ))}
        </Select>
        <Input
          type="date"
          label={t('filters.from')}
          value={filters.from ?? ''}
          max={filters.to}
          onChange={(event) => onChange('from', event.target.value)}
        />
        <Input
          type="date"
          label={t('filters.to')}
          value={filters.to ?? ''}
          min={filters.from}
          error={datesBackwards ? t('filters.datesBackwards') : undefined}
          onChange={(event) => onChange('to', event.target.value)}
        />
      </div>
      {hasFilters && (
        <Button variant="secondary" className={styles.clear} onClick={onClear}>
          {t('filters.clear')}
        </Button>
      )}
    </Card>
  )
}
