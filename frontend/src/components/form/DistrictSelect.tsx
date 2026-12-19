import { useActiveDistricts } from './masterDataQueries'
import { MasterDataSelect, type MasterDataSelectProps } from './MasterDataSelect'

/** Drop-down of the active districts (ATC-098). The value is the district id as text. */
export function DistrictSelect(props: MasterDataSelectProps) {
  const districts = useActiveDistricts()
  return (
    <MasterDataSelect
      rows={districts.data}
      isPending={districts.isPending}
      isError={districts.isError}
      {...props}
    />
  )
}
