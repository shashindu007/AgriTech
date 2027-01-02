import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { FilterPanel, FilterSelect } from '../../../components/form'
import { Input, Select } from '../../../components/ui'
import { readDate } from '../../../lib/addressValues'
import { nameIn, sortByName } from '../../../lib/names'
import { isQuantity } from '../../../lib/quantity'
import { useTyped } from '../../../lib/useTyped'
import { useListingFilterOptions, type FilterChoice } from '../api/queries'
import { LISTING_KINDS, type FilterName, type ListingFilters } from '../hooks/useMarketAddress'

type ListingFilterPanelProps = {
  filters: ListingFilters
  onChange: (name: FilterName, value: string) => void
  onClear: () => void
}

/**
 * Filters of the Market page (ATC-058). The results change as soon as a filter changes. Crops,
 * districts and grades are only the ones for sale now.
 */
export function ListingFilterPanel({
  filters,
  onChange,
  onClear,
}: Readonly<ListingFilterPanelProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const options = useListingFilterOptions()
  const count = Object.keys(filters).length

  const language = i18n.language
  const named = (rows: readonly FilterChoice[] = []) =>
    sortByName(rows, language).map((row) => ({
      value: String(row.id),
      label: nameIn(row, language),
    }))

  const lists = [
    {
      name: 'cropId',
      label: t('filters.crop'),
      all: t('filters.allCrops'),
      choices: named(options.data?.crops),
    },
    {
      name: 'districtId',
      label: t('filters.district'),
      all: t('filters.allDistricts'),
      choices: named(options.data?.districts),
    },
    {
      name: 'grade',
      label: t('filters.grade'),
      all: t('filters.allGrades'),
      choices: (options.data?.grades ?? []).map((code) => ({
        value: code,
        label: t('listing.gradeCode', { code }),
      })),
    },
  ] as const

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
      {lists.map(({ name, label, all, choices }) => (
        <FilterSelect
          key={name}
          label={label}
          all={all}
          choices={options.data && choices}
          value={String(filters[name] ?? '')}
          gone={t('filters.notForSale')}
          hint={options.isError && !options.data ? t('filters.listError') : undefined}
          onChange={(value) => onChange(name, value)}
        />
      ))}
      <Select
        label={t('filters.kind')}
        value={filters.kind ?? ''}
        onChange={(event) => onChange('kind', event.target.value)}
      >
        <option value="">{t('filters.allKinds')}</option>
        {LISTING_KINDS.map((kind) => (
          <option key={kind} value={kind}>
            {t(`listing.${kind}`)}
          </option>
        ))}
      </Select>
      <MinimumField value={filters.minKg ?? ''} onChange={(value) => onChange('minKg', value)} />
      <ReadyByField
        value={filters.readyBy ?? ''}
        onChange={(value) => onChange('readyBy', value)}
      />
    </FilterPanel>
  )
}

type TypedFieldProps = Readonly<{ value: string; onChange: (value: string) => void }>

/** The quantity is used on Enter or when leaving the field, not after every digit. */
function MinimumField({ value, onChange }: TypedFieldProps) {
  const { t } = useTranslation('marketplace')
  const [typed, setTyped] = useTyped(value)
  const [wrong, setWrong] = useState(false)
  const use = () => {
    const next = typed.trim()
    setWrong(!isQuantity(next))
    if (isQuantity(next) && next !== value) onChange(next)
  }

  return (
    <Input
      label={t('filters.minKg')}
      hint={t('filters.minKgHint')}
      error={wrong ? t('errors.quantityInvalid') : undefined}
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

/** A year is typed digit by digit (0002, 0020, ...), so only a full one is used. */
function ReadyByField({ value, onChange }: TypedFieldProps) {
  const { t } = useTranslation('marketplace')
  const [typed, setTyped] = useTyped(value)

  return (
    <Input
      type="date"
      label={t('filters.readyBy')}
      hint={t('filters.readyByHint')}
      value={typed}
      onChange={(event) => {
        const next = event.target.value
        setTyped(next)
        if (next === '' || (readDate(next) && next >= '2000')) onChange(next)
      }}
    />
  )
}
