import type { ComponentProps } from 'react'
import { useTranslation } from 'react-i18next'
import { nameIn, sortByName, type TranslatedNames } from '../../lib/names'
import { Select } from '../ui'

export type MasterDataSelectProps = Omit<ComponentProps<typeof Select>, 'children'> & {
  /** Text of the empty first choice. Defaults to "Choose…". */
  placeholder?: string
}

type Row = TranslatedNames & { id?: number }

type Props = MasterDataSelectProps & {
  rows: readonly Row[] | undefined
  isPending: boolean
  isError: boolean
}

/**
 * The design-system Select filled with a master list. The value of each choice is the row id
 * as text ("" for no choice). Names are in the screen's language and sorted by it.
 */
export function MasterDataSelect({
  rows,
  isPending,
  isError,
  placeholder,
  error,
  disabled,
  ...props
}: Props) {
  const { t, i18n } = useTranslation()
  const sorted = sortByName(rows ?? [], i18n.language)

  return (
    <Select
      {...props}
      disabled={disabled || isPending}
      error={error ?? (isError ? t('select.loadError') : undefined)}
    >
      <option value="">
        {isPending ? t('select.loading') : (placeholder ?? t('select.choose'))}
      </option>
      {sorted.map((row) => (
        <option key={row.id} value={String(row.id)}>
          {nameIn(row, i18n.language)}
        </option>
      ))}
    </Select>
  )
}
