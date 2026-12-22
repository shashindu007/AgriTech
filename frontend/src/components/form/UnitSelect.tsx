import { useActiveUnits, type Unit } from './masterDataQueries'
import { MasterDataSelect, type MasterDataSelectProps } from './MasterDataSelect'

type UnitKind = NonNullable<Unit['kind']>

type UnitSelectProps = MasterDataSelectProps & {
  /** Only units of this kind (or these), for example 'WEIGHT' for a harvest or 'AREA' for a plot. */
  kind?: UnitKind | readonly UnitKind[]
  /** The unit of a saved record. It stays in the list when it was deactivated later. */
  saved?: Unit
}

/** Drop-down of the active units (ATC-098). The value is the unit id as text. */
export function UnitSelect({ kind, saved, ...props }: UnitSelectProps) {
  const units = useActiveUnits()
  const kinds = kind && [kind].flat()
  const active = kinds
    ? units.data?.filter((unit) => unit.kind && kinds.includes(unit.kind))
    : units.data
  const rows = saved && active?.every((unit) => unit.id !== saved.id) ? [...active, saved] : active
  return (
    <MasterDataSelect rows={rows} isPending={units.isPending} isError={units.isError} {...props} />
  )
}
