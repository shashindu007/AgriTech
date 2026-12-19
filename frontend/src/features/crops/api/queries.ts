// Reads crop data for the crop record forms. Types come from the backend's OpenAPI description
// (npm run generate:api), never written by hand.
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type Variety = components['schemas']['VarietyResponse']

/** Kept for 30 minutes, like the other master lists: an administrator changes them rarely. */
const STALE_TIME = 30 * 60 * 1000

export const cropKeys = {
  varieties: (cropId: number) => ['crops', 'varieties', cropId] as const,
}

/** The active varieties of one crop (ATC-098). Nothing is asked until a crop is chosen. */
export function useVarieties(cropId: number | undefined) {
  return useQuery({
    queryKey: cropKeys.varieties(cropId ?? 0),
    queryFn: ({ signal }) =>
      api.get<Variety[]>(`/api/crops/crops/${String(cropId)}/varieties`, signal),
    select: (varieties) => varieties.filter((variety) => variety.active),
    enabled: cropId !== undefined,
    staleTime: STALE_TIME,
  })
}
