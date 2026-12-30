import { Select } from '../ui'

type FilterSelectProps = {
  label: string
  /** The first choice: do not filter */
  all: string
  /** Undefined until the choices are loaded */
  choices: readonly { value: string; label: string }[] | undefined
  /** The chosen value, or "" */
  value: string
  /** Stands for a chosen value that is not in the list any more */
  gone: string
  hint?: string
  onChange: (value: string) => void
}

/** A filter with the choices that have results now (ATC-058, ATC-080). */
export function FilterSelect({
  label,
  all,
  choices,
  value,
  gone,
  hint,
  onChange,
}: Readonly<FilterSelectProps>) {
  const isGone = choices && value && !choices.some((choice) => choice.value === value)
  return (
    <Select
      label={label}
      value={value}
      disabled={!choices}
      hint={hint}
      onChange={(event) => onChange(event.target.value)}
    >
      <option value="">{all}</option>
      {/* From an old link: without it the list would say "All" while a filter is on */}
      {isGone && <option value={value}>{gone}</option>}
      {choices?.map((choice) => (
        <option key={choice.value} value={choice.value}>
          {choice.label}
        </option>
      ))}
    </Select>
  )
}
