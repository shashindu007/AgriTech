import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { FilterPanel, FilterSelect } from '../../../components/form'
import { Input, Select } from '../../../components/ui'
import { isMoney } from '../../../lib/money'
import { nameIn, sortByName } from '../../../lib/names'
import { useTyped } from '../../../lib/useTyped'
import { useSupplyFilterOptions, type SupplyChoice } from '../api/supplies'
import type { SupplyFilterName, SupplyFilters } from '../hooks/useSupplyAddress'

type SupplyFilterPanelProps = {
  filters: SupplyFilters
  onChange: (name: SupplyFilterName, value: string) => void
  onClear: () => void
}

/**
 * Filters of the Farm supplies page (ATC-080). The results change as soon as a filter changes.
 * Categories, crops and districts are only the ones that have a product now.
 */
export function SupplyFilterPanel({
  filters,
  onChange,
  onClear,
}: Readonly<SupplyFilterPanelProps>) {
  const { t, i18n } = useTranslation('inputshop')
  const options = useSupplyFilterOptions()
  const count = Object.keys(filters).length
  const language = i18n.language

  const named = (rows: readonly SupplyChoice[] = []) =>
    rows.map((row) => ({ value: String(row.id), label: nameIn(row, language) }))
  const byName = (rows: readonly SupplyChoice[] = []) => named(sortByName(rows, language))

  const lists = [
    {
      name: 'categoryId',
      label: t('filters.category'),
      all: t('filters.allCategories'),
      choices: named(options.data?.categories),
    },
    {
      name: 'cropId',
      label: t('filters.crop'),
      all: t('filters.allCrops'),
      hint: t('filters.cropHint'),
      choices: byName(options.data?.crops),
    },
    {
      name: 'districtId',
      label: t('filters.district'),
      all: t('filters.allDistricts'),
      choices: byName(options.data?.districts),
    },
  ] as const
  const listError = options.isError && !options.data ? t('filters.listError') : undefined
  const { minPrice = '', maxPrice = '' } = filters
  const wrongOrder = minPrice !== '' && maxPrice !== '' && Number(minPrice) > Number(maxPrice)

  return (
    <FilterPanel
      labels={{
        button: count > 0 ? t('filters.buttonCount', { count }) : t('filters.button'),
        group: t('filters.label'),
        clear: t('filters.clear'),
      }}
      inUse={count > 0}
      onClear={onClear}
    >
      {lists.map((list) => (
        <FilterSelect
          key={list.name}
          label={list.label}
          all={list.all}
          choices={options.data && list.choices}
          value={String(filters[list.name] ?? '')}
          gone={t('filters.nothingNow')}
          hint={listError ?? ('hint' in list ? list.hint : undefined)}
          onChange={(value) => onChange(list.name, value)}
        />
      ))}
      <Select
        label={t('filters.stock')}
        value={filters.inStock ?? ''}
        onChange={(event) => onChange('inStock', event.target.value)}
      >
        <option value="">{t('filters.allStock')}</option>
        <option value="true">{t('filters.inStock')}</option>
      </Select>
      <PriceField
        label={t('filters.minPrice')}
        value={minPrice}
        onChange={(value) => onChange('minPrice', value)}
      />
      <PriceField
        label={t('filters.maxPrice')}
        value={maxPrice}
        problem={wrongOrder ? t('filters.priceOrder') : undefined}
        onChange={(value) => onChange('maxPrice', value)}
      />
    </FilterPanel>
  )
}

type PriceFieldProps = Readonly<{
  label: string
  value: string
  /** What is wrong with a price that is used */
  problem?: string
  onChange: (value: string) => void
}>

/** The price is used on Enter or when leaving the field, not after every digit. */
function PriceField({ label, value, problem, onChange }: PriceFieldProps) {
  const { t } = useTranslation('inputshop')
  const [typed, setTyped] = useTyped(value)
  const [wrong, setWrong] = useState(false)
  const use = () => {
    const next = typed.trim()
    setWrong(!isMoney(next))
    if (isMoney(next) && next !== value) onChange(next)
  }

  return (
    <Input
      label={label}
      error={wrong ? t('filters.priceInvalid') : problem}
      inputMode="decimal"
      enterKeyHint="done"
      autoComplete="off"
      value={typed}
      onChange={(event) => {
        setTyped(event.target.value)
        setWrong(false)
      }}
      onBlur={use}
      onKeyDown={(event) => {
        if (event.key === 'Enter') use()
      }}
    />
  )
}
