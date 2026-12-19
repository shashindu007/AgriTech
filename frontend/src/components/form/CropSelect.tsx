import { useActiveCrops } from './masterDataQueries'
import { MasterDataSelect, type MasterDataSelectProps } from './MasterDataSelect'

/** Drop-down of the active crops (ATC-098). The value is the crop id as text. */
export function CropSelect(props: MasterDataSelectProps) {
  const crops = useActiveCrops()
  return (
    <MasterDataSelect
      rows={crops.data}
      isPending={crops.isPending}
      isError={crops.isError}
      {...props}
    />
  )
}
