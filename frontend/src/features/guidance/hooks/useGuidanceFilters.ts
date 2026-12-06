import { useCallback, useMemo } from 'react'
import { useSearchParams } from 'react-router'
import type { CropStage, GuidanceFilters, GuidanceTopic } from '../api/queries'

/** Topics in the order of the work on a farm, as the server lists them. */
export const TOPICS = [
  'LAND_PREP',
  'PLANTING',
  'IRRIGATION',
  'FERTILIZER',
  'PEST_DISEASE',
  'SAFE_HANDLING',
  'HARVEST',
] as const satisfies readonly GuidanceTopic[]

/** Crop stages in order, the same as a crop cycle's stages. */
export const STAGES = [
  'LAND_PREP',
  'PLANTING',
  'GROWING',
  'FLOWERING',
  'HARVESTING',
  'COMPLETED',
] as const satisfies readonly CropStage[]

/** The address keys of the filters, the same names the server uses. */
export const FILTER_NAMES = ['cropId', 'stage', 'topic'] as const
export type FilterName = (typeof FILTER_NAMES)[number]

/** A database ID: a whole number from 1. Anything else is ignored. */
function readId(value: string | null): number | undefined {
  if (value === null || !/^\d{1,9}$/.test(value)) {
    return undefined
  }
  const id = Number(value)
  return id >= 1 ? id : undefined
}

/**
 * Reads the filters from the page address. A value that is not valid is left out, so a
 * broken or old link still shows guidance instead of an error.
 */
export function readGuidanceFilters(params: URLSearchParams): GuidanceFilters {
  const filters: GuidanceFilters = {
    cropId: readId(params.get('cropId')),
    stage: STAGES.find((stage) => stage === params.get('stage')),
    topic: TOPICS.find((topic) => topic === params.get('topic')),
  }
  // Leave out empty filters, so the cache key and the request stay short
  return Object.fromEntries(
    Object.entries(filters).filter(([, value]) => value !== undefined),
  ) as GuidanceFilters
}

/**
 * The guidance filters (ATC-039), kept in the page address (for example
 * /guidance?topic=PLANTING&cropId=3). A reload or a shared link shows the same guidance.
 * Changes replace the address instead of adding to the history.
 */
export function useGuidanceFilters() {
  const [searchParams, setSearchParams] = useSearchParams()
  const filters = useMemo(() => readGuidanceFilters(searchParams), [searchParams])

  const setFilter = useCallback(
    (name: FilterName, value: string) => {
      setSearchParams(
        (current) => {
          const next = new URLSearchParams(current)
          if (value) {
            next.set(name, value)
          } else {
            next.delete(name)
          }
          return next
        },
        { replace: true },
      )
    },
    [setSearchParams],
  )

  const clearFilters = useCallback(() => {
    setSearchParams(
      (current) => {
        const next = new URLSearchParams(current)
        FILTER_NAMES.forEach((name) => next.delete(name))
        return next
      },
      { replace: true },
    )
  }, [setSearchParams])

  return { filters, setFilter, clearFilters, hasFilters: Object.keys(filters).length > 0 }
}
