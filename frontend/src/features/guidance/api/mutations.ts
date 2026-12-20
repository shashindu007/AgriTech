// Review and publish guidance by an administrator (ATC-042): write a draft, send it for review,
// publish it or send it back, correct or archive published guidance. Types come from the
// backend's OpenAPI description, never written by hand.
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ApiError, api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import {
  ADMIN_GUIDANCE_PATH,
  adminGuidanceKeys,
  guidanceKeys,
  type AdminGuidanceArticle,
} from './queries'

export type SaveGuidanceArticle = components['schemas']['SaveGuidanceArticleRequest']
export type CorrectGuidanceArticle = components['schemas']['CorrectGuidanceArticleRequest']
export type TranslateGuidanceArticle = components['schemas']['TranslateGuidanceArticleRequest']

/**
 * A review step that is one button, with a reason where the server asks for one. Publishing a
 * Sinhala safety article needs its wording checked first (ATC-046).
 */
export type GuidanceAction =
  | { action: 'submit' }
  | { action: 'publish'; safetyWordingChecked?: boolean }
  | { action: 'send-back'; reason: string }
  | { action: 'archive'; reason: string }

/**
 * After a change: the saved article is shown at once, and the lists are asked again. Farmers'
 * lists too, as publishing, correcting and archiving change what they see.
 */
function useAfterChange() {
  const queryClient = useQueryClient()
  return (article: AdminGuidanceArticle) => {
    if (article.id !== undefined) {
      queryClient.setQueryData(adminGuidanceKeys.article(article.id), article)
    }
    return Promise.all([
      queryClient.invalidateQueries({ queryKey: adminGuidanceKeys.all }),
      queryClient.invalidateQueries({ queryKey: guidanceKeys.all }),
    ])
  }
}

/** Saves a new draft. */
export function useCreateGuidanceArticle() {
  const afterChange = useAfterChange()
  return useMutation({
    mutationFn: (article: SaveGuidanceArticle) =>
      api.post<AdminGuidanceArticle>(ADMIN_GUIDANCE_PATH, article),
    onSuccess: afterChange,
  })
}

/** Changes a draft, or corrects an article in review before it is published. */
export function useUpdateGuidanceArticle(id: number) {
  const afterChange = useAfterChange()
  return useMutation({
    mutationFn: (article: SaveGuidanceArticle) =>
      api.put<AdminGuidanceArticle>(`${ADMIN_GUIDANCE_PATH}/${id}`, article),
    onSuccess: afterChange,
  })
}

/**
 * Adds the article in another language, as a new draft with the same tags and source (ATC-046).
 * When it is refused, the article is read again: another admin may have added that language.
 */
export function useTranslateGuidanceArticle(id: number) {
  const queryClient = useQueryClient()
  const afterChange = useAfterChange()
  return useMutation({
    mutationFn: (translation: TranslateGuidanceArticle) =>
      api.post<AdminGuidanceArticle>(`${ADMIN_GUIDANCE_PATH}/${id}/translations`, translation),
    onSuccess: afterChange,
    onError: (error) =>
      error instanceof ApiError && error.status === 409
        ? queryClient.invalidateQueries({ queryKey: adminGuidanceKeys.article(id) })
        : undefined,
  })
}

/** Corrects published guidance, with the reason. It stays published. */
export function useCorrectGuidanceArticle(id: number) {
  const afterChange = useAfterChange()
  return useMutation({
    mutationFn: (correction: CorrectGuidanceArticle) =>
      api.post<AdminGuidanceArticle>(`${ADMIN_GUIDANCE_PATH}/${id}/correct`, correction),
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

/** Sends for review, publishes, sends back or archives an article. */
export function useGuidanceAction(id: number) {
  const afterChange = useAfterChange()
  return useMutation({
    mutationFn: (step: GuidanceAction) =>
      api.post<AdminGuidanceArticle>(`${ADMIN_GUIDANCE_PATH}/${id}/${step.action}`, stepBody(step)),
    onSuccess: afterChange,
  })
}
