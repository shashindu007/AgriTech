// Reads the signed-in farmer's farm calendar (ATC-024).
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { reminderKeys } from './reminderQueries'

export type Timeline = components['schemas']['TimelineResponse']
export type TimelineItem = components['schemas']['TimelineItemResponse']

/** Asked again, so a reminder becomes "Late" on a page that stays open */
const REFRESH = 5 * 60 * 1000

/**
 * Everything from the first to the last day, for the whole farm or one crop. Without internet the
 * request must fail, not wait, so the farmer sees a message instead of "Loading" for ever.
 */
export function useTimeline(from: string, to: string, cropId: number | undefined) {
  const query = new URLSearchParams({ from, to })
  if (cropId !== undefined) query.set('cropCycleId', String(cropId))
  const address = `/api/crops/timeline?${query.toString()}`
  return useQuery({
    // Under the key of the reminders, so a saved reminder loads the calendar again
    queryKey: [...reminderKeys.all, 'timeline', address],
    queryFn: ({ signal }) => api.get<Timeline>(address, signal),
    networkMode: 'always',
    refetchOnReconnect: true,
    refetchInterval: REFRESH,
    // Work that was added on another page a moment ago must be here too
    staleTime: 0,
  })
}
