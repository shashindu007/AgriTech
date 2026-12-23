import { useId, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Button, Input, Select } from '../../../components/ui'
import { readDate } from '../../../lib/addressValues'
import { nameIn, sortByName } from '../../../lib/names'
import { isQuantity } from '../../../lib/quantity'
import { useListingFilterOptions, type FilterChoice } from '../api/queries'
import { LISTING_KINDS, type FilterName, type ListingFilters } from '../hooks/useMarketAddress'
import styles from './ListingFilterPanel.module.css'

type ListingFilterPanelProps = {
  filters: ListingFilters
  onChange: (name: FilterName, value: string) => void
  onClear: () => void
}

/**
 * Filters of the Market page (ATC-058). The results change as soon as a filter changes. On a phone
 * the fields open with a button, so the produce stays near the top. Crops, districts and grades
 * are only the ones for sale now.
 */
export function ListingFilterPanel({
  filters,
  onChange,
  onClear,
}: Readonly<ListingFilterPanelProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const options = useListingFilterOptions()
  const fieldsId = useId()
  const [open, setOpen] = useState(false)
  // A new key empties the typed fields too, also a value with a mistake that was never used
  const [cleared, setCleared] = useState(0)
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
    <div className={styles.panel}>
      <Button
        variant="secondary"
        className={styles.toggle}
        aria-expanded={open}
        aria-controls={fieldsId}
        onClick={() => setOpen(!open)}
      >
        {count > 0 ? t('filters.buttonCount', { count }) : t('filters.button')}
      </Button>
      <div
        id={fieldsId}
        role="group"
        aria-label={t('filters.label')}
        className={open ? styles.body : `${styles.body} ${styles.closed}`}
      >
        <div key={cleared} className={styles.fields}>
          {lists.map(({ name, label, all, choices }) => {
            const chosen = String(filters[name] ?? '')
            const gone = options.data && chosen && !choices.some(({ value }) => value === chosen)
            return (
              <Select
                key={name}
                label={label}
                value={chosen}
                disabled={!options.data}
                hint={options.isError && !options.data ? t('filters.listError') : undefined}
                onChange={(event) => onChange(name, event.target.value)}
              >
                <option value="">{all}</option>
                {/* From an old link: without it the list would say "All" while a filter is on */}
                {gone && <option value={chosen}>{t('filters.notForSale')}</option>}
                {choices.map(({ value, label: text }) => (
                  <option key={value} value={value}>
                    {text}
                  </option>
                ))}
              </Select>
            )
          })}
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
          <MinimumField
            value={filters.minKg ?? ''}
            onChange={(value) => onChange('minKg', value)}
          />
          <ReadyByField
            value={filters.readyBy ?? ''}
            onChange={(value) => onChange('readyBy', value)}
          />
        </div>
        {count > 0 && (
          <Button
            variant="secondary"
            className={styles.clear}
            onClick={() => {
              setCleared(cleared + 1)
              onClear()
            }}
          >
            {t('filters.clear')}
          </Button>
        )}
      </div>
    </div>
  )
}

type TypedFieldProps = Readonly<{ value: string; onChange: (value: string) => void }>

/** What is typed now. It follows the address when that changes, for example with Back. */
function useTyped(value: string) {
  const [typed, setTyped] = useState(value)
  const [last, setLast] = useState(value)
  if (value !== last) {
    setLast(value)
    setTyped(value)
  }
  return [typed, setTyped] as const
}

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
