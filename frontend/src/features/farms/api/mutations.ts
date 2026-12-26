// Changes to the signed-in farmer's farms and plots (ATC-010). Every change asks for the farm
// and plot lists again, because a plot changes its farm's plot count.
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { farmKeys, type Farm, type Plot } from './queries'

export type FarmValues = components['schemas']['SaveFarmRequest']
export type NewPlot = components['schemas']['CreatePlotRequest']
export type PlotValues = components['schemas']['UpdatePlotRequest']

function useRefreshFarmLists() {
  const queryClient = useQueryClient()
  return () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: farmKeys.farms }),
      queryClient.invalidateQueries({ queryKey: farmKeys.plots }),
    ])
}

export function useSaveFarm() {
  const refresh = useRefreshFarmLists()
  return useMutation({
    mutationFn: ({ id, ...values }: FarmValues & { id?: number }) =>
      id === undefined
        ? api.post<Farm>('/api/farms/farms', values)
        : api.put<Farm>(`/api/farms/farms/${id}`, values),
    onSettled: () => refresh(),
  })
}

export function useSavePlot() {
  const refresh = useRefreshFarmLists()
  return useMutation({
    mutationFn: (plot: (PlotValues & { id: number }) | NewPlot) =>
      'id' in plot
        ? api.put<Plot>(`/api/farms/plots/${plot.id}`, {
            name: plot.name,
            areaValue: plot.areaValue,
            areaUnitCode: plot.areaUnitCode,
            measurements: plot.measurements,
            location: plot.location,
            conditions: plot.conditions,
          } satisfies PlotValues)
        : api.post<Plot>('/api/farms/plots', plot),
    onSettled: () => refresh(),
  })
}

/** Removes a plot from the lists. The server archives it, so its crop records stay. */
export function useArchivePlot() {
  const refresh = useRefreshFarmLists()
  return useMutation({
    mutationFn: (plotId: number) => api.delete(`/api/farms/plots/${plotId}`),
    onSettled: () => refresh(),
  })
}
