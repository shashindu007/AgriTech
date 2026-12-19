import { useActiveUnits, type Unit } from './masterDataQueries'
import { MasterDataSelect, type MasterDataSelectProps } from './MasterDataSelect'

type UnitSelectProps = MasterDataSelectProps & {
  /** Only units of this kind, for example 'WEIGHT' for a harvest or 'AREA' for a plot. */
  kind?: NonNullable<Unit['kind']>
}

/** Drop-down of the active units (ATC-098). The value is the unit id as text. */
export function UnitSelect({ kind, ...props }: UnitSelectProps) {
  const units = useActiveUnits()
  const rows = kind ? units.data?.filter((unit) => unit.kind === kind) : units.data
  return (
    <MasterDataSelect rows={rows} isPending={units.isPending} isError={units.isError} {...props} />
  )
}
