import { useActiveUnits, type Unit } from './masterDataQueries'
import { MasterDataSelect, type MasterDataSelectProps } from './MasterDataSelect'

type UnitKind = NonNullable<Unit['kind']>

type UnitSelectProps = MasterDataSelectProps & {
  /** Only units of this kind (or these), for example 'WEIGHT' for a harvest or 'AREA' for a plot. */
  kind?: UnitKind | readonly UnitKind[]
}

/** Drop-down of the active units (ATC-098). The value is the unit id as text. */
export function UnitSelect({ kind, ...props }: UnitSelectProps) {
  const units = useActiveUnits()
  const kinds = kind && [kind].flat()
  const rows = kinds
    ? units.data?.filter((unit) => unit.kind && kinds.includes(unit.kind))
    : units.data
  return (
    <MasterDataSelect rows={rows} isPending={units.isPending} isError={units.isError} {...props} />
  )
}
