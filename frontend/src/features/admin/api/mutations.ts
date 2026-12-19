// Changes the master lists (ATC-098). After every change, both the administrator's lists and the
// shared drop-downs (components/form) load again, so new forms show the change at once.
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import { masterDataKeys } from '../../../components/form'
import {
  BASE,
  masterListKeys,
  type Crop,
  type SaveCropRequest,
  type SaveVarietyRequest,
  type UpdateListNamesRequest,
  type Variety,
} from './queries'

/** The lists an administrator can change. Districts and units have fixed rows: rename only. */
export type ListKind = 'crops' | 'varieties' | 'districts' | 'units'

function useRefreshLists() {
  const queryClient = useQueryClient()
  return () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: masterListKeys.all }),
      queryClient.invalidateQueries({ queryKey: masterDataKeys.all }),
    ])
}

/** Adds a crop (no id) or changes one (with id). */
export function useSaveCrop() {
  const refresh = useRefreshLists()
  return useMutation({
    mutationFn: ({ id, body }: { id?: number; body: SaveCropRequest }) =>
      id === undefined
        ? api.post<Crop>(`${BASE}/crops`, body)
        : api.put<Crop>(`${BASE}/crops/${id}`, body),
    onSuccess: refresh,
  })
}

/** Adds a variety to a crop (no id) or changes one (with id). */
export function useSaveVariety(cropId: number) {
  const refresh = useRefreshLists()
  return useMutation({
    mutationFn: ({ id, body }: { id?: number; body: SaveVarietyRequest }) =>
      id === undefined
        ? api.post<Variety>(`${BASE}/crops/${cropId}/varieties`, body)
        : api.put<Variety>(`${BASE}/varieties/${id}`, body),
    onSuccess: refresh,
  })
}

/** Renames a district or a unit. Its code, province and factor never change. */
export function useRenameListItem(kind: 'districts' | 'units') {
  const refresh = useRefreshLists()
  return useMutation({
    mutationFn: ({ id, body }: { id: number; body: UpdateListNamesRequest }) =>
      api.put<unknown>(`${BASE}/${kind}/${id}`, body),
    onSuccess: refresh,
  })
}

/** Deactivates a row (new forms stop offering it; old records keep it) or activates it again. */
export function useSetActive(kind: ListKind) {
  const refresh = useRefreshLists()
  return useMutation({
    mutationFn: ({ id, active }: { id: number; active: boolean }) =>
      api.post<unknown>(`${BASE}/${kind}/${id}/${active ? 'activate' : 'deactivate'}`),
    onSuccess: refresh,
  })
}
