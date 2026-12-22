import { useActiveUnits, type Unit } from './masterDataQueries'
import { MasterDataSelect, type MasterDataSelectProps } from './MasterDataSelect'

type UnitSelectProps = MasterDataSelectProps & {
  /** Only units of this kind, for example 'WEIGHT' for a harvest or 'AREA' for a plot. */
  kind?: NonNullable<Unit['kind']>
  /** The unit of a saved record. It stays in the list when it was deactivated later. */
  saved?: Unit
}

/** Drop-down of the active units (ATC-098). The value is the unit id as text. */
export function UnitSelect({ kind, saved, ...props }: UnitSelectProps) {
  const units = useActiveUnits()
  const active = kind ? units.data?.filter((unit) => unit.kind === kind) : units.data
  const rows = saved && active?.every((unit) => unit.id !== saved.id) ? [...active, saved] : active
  return (
    <MasterDataSelect rows={rows} isPending={units.isPending} isError={units.isError} {...props} />
  )
}
