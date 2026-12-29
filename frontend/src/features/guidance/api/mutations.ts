// Write and review guidance. Administrators (ATC-042) and officers (ATC-041) write a draft and send
// it for review; only administrators publish it, send it back, correct or archive it. Types come from the
// backend's OpenAPI description, never written by hand.
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ApiError, api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import {
  DESK_PATHS,
  deskKeys,
  guidanceKeys,
  type AdminGuidanceArticle,
  type GuidanceDesk,
} from './queries'

export type SaveGuidanceArticle = components['schemas']['SaveGuidanceArticleRequest']
export type CorrectGuidanceArticle = components['schemas']['CorrectGuidanceArticleRequest']
export type TranslateGuidanceArticle = components['schemas']['TranslateGuidanceArticleRequest']

/**
 * A review step that is one button, with a reason where the server asks for one. Publishing a
 * Sinhala safety article needs its wording checked first (ATC-046).
 */
export type GuidanceAction =
  | { action: 'publish'; safetyWordingChecked?: boolean }
  | { action: 'send-back'; reason: string }
  | { action: 'archive'; reason: string }

/**
 * After a change: the saved article is shown at once, and the lists are asked again. Farmers'
 * lists too, as publishing, correcting and archiving change what they see.
 */
function useAfterChange(desk: GuidanceDesk) {
  const queryClient = useQueryClient()
  return (article: AdminGuidanceArticle) => {
    if (article.id !== undefined) {
      queryClient.setQueryData(deskKeys.article(desk, article.id), article)
    }
    return Promise.all([
      queryClient.invalidateQueries({ queryKey: deskKeys.all }),
      queryClient.invalidateQueries({ queryKey: guidanceKeys.all }),
    ])
  }
}

/** Saves a new draft. */
export function useCreateGuidanceArticle(desk: GuidanceDesk) {
  const afterChange = useAfterChange(desk)
  return useMutation({
    mutationFn: (article: SaveGuidanceArticle) =>
      api.post<AdminGuidanceArticle>(DESK_PATHS[desk], article),
    onSuccess: afterChange,
  })
}

/** Changes a draft, or corrects an article in review before it is published. */
export function useUpdateGuidanceArticle(desk: GuidanceDesk, id: number) {
  const afterChange = useAfterChange(desk)
  return useMutation({
    mutationFn: (article: SaveGuidanceArticle) =>
      api.put<AdminGuidanceArticle>(`${DESK_PATHS[desk]}/${id}`, article),
    onSuccess: afterChange,
  })
}

/**
 * Adds the article in another language, as a new draft with the same tags and source (ATC-046).
 * When it is refused, the article is read again: another admin may have added that language.
 */
export function useTranslateGuidanceArticle(id: number) {
  const queryClient = useQueryClient()
  const afterChange = useAfterChange('admin')
  return useMutation({
    mutationFn: (translation: TranslateGuidanceArticle) =>
      api.post<AdminGuidanceArticle>(`${DESK_PATHS.admin}/${id}/translations`, translation),
    onSuccess: afterChange,
    onError: (error) =>
      error instanceof ApiError && error.status === 409
        ? queryClient.invalidateQueries({ queryKey: deskKeys.article('admin', id) })
        : undefined,
  })
}

/** Corrects published guidance, with the reason. It stays published. */
export function useCorrectGuidanceArticle(id: number) {
  const afterChange = useAfterChange('admin')
  return useMutation({
    mutationFn: (correction: CorrectGuidanceArticle) =>
      api.post<AdminGuidanceArticle>(`${DESK_PATHS.admin}/${id}/correct`, correction),
    onSuccess: afterChange,
  })
}

/** What a step sends with it, or nothing. */
function stepBody(step: GuidanceAction) {
  if ('reason' in step) {
    return { reason: step.reason }
  }
  return step.action === 'publish' && step.safetyWordingChecked
    ? { safetyWordingChecked: true }
    : undefined
}

/** Sends a draft for review. */
export function useSubmitGuidanceArticle(desk: GuidanceDesk, id: number) {
  const afterChange = useAfterChange(desk)
  return useMutation({
    mutationFn: () => api.post<AdminGuidanceArticle>(`${DESK_PATHS[desk]}/${id}/submit`),
    onSuccess: afterChange,
  })
}

/** Publishes, sends back or archives an article. Only for administrators. */
export function useGuidanceAction(id: number) {
  const afterChange = useAfterChange('admin')
  return useMutation({
    mutationFn: (step: GuidanceAction) =>
      api.post<AdminGuidanceArticle>(`${DESK_PATHS.admin}/${id}/${step.action}`, stepBody(step)),
    onSuccess: afterChange,
  })
}
