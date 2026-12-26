// Reads the signed-in farmer's farms and plots (ATC-010) and the lists the forms offer.
// Types come from the backend's OpenAPI description (npm run generate:api), never written by hand.
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type Farm = components['schemas']['FarmResponse']
export type Plot = components['schemas']['PlotResponse']
export type FarmFormOptions = components['schemas']['FarmFormOptionsResponse']
export type PlotChange = components['schemas']['PlotChangeResponse']

export const farmKeys = {
  farms: ['farms', 'farms'] as const,
  plots: ['farms', 'plots'] as const,
  formOptions: ['farms', 'form-options'] as const,
  // Under plots, so every plot change also asks for the history again
  plotChanges: (plotId: number) => ['farms', 'plots', plotId, 'changes'] as const,
}

/** My farms, by name, each with the number of plots in use. */
export function useFarms() {
  return useQuery({
    queryKey: farmKeys.farms,
    queryFn: ({ signal }) => api.get<Farm[]>('/api/farms/farms', signal),
  })
}

/** All my plots in use, on all my farms. The page groups them by farm. */
export function usePlots() {
  return useQuery({
    queryKey: farmKeys.plots,
    queryFn: ({ signal }) => api.get<Plot[]>('/api/farms/plots', signal),
  })
}

/** Districts and land area units. They hardly ever change, so they are kept for a day. */
export function useFarmFormOptions() {
  return useQuery({
    queryKey: farmKeys.formOptions,
    queryFn: ({ signal }) => api.get<FarmFormOptions>('/api/farms/form-options', signal),
    staleTime: 24 * 60 * 60 * 1000,
  })
}

/** The history of one plot (ATC-015), newest first. Asked for when the farmer opens it. */
export function usePlotChanges(plotId: number) {
  return useQuery({
    queryKey: farmKeys.plotChanges(plotId),
    queryFn: ({ signal }) => api.get<PlotChange[]>(`/api/farms/plots/${plotId}/changes`, signal),
  })
}
