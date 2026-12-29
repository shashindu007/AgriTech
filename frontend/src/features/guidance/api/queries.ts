// Reads published farming guidance (ATC-039) from the server. Types come from the backend's
// OpenAPI description (npm run generate:api), never written by hand.
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type GuidanceList = components['schemas']['GuidanceListResponse']
export type GuidanceSummary = components['schemas']['GuidanceArticleSummary']
export type GuidanceArticle = components['schemas']['GuidanceArticleResponse']
export type GuidanceFilterOptions = components['schemas']['GuidanceFilterOptionsResponse']
export type GuidanceTopic = NonNullable<GuidanceSummary['topic']>
export type CropStage = NonNullable<GuidanceSummary['cropStage']>
export type GuidanceLanguage = NonNullable<GuidanceSummary['language']>

/** What the farmer is looking for. A filter that is not chosen is left out (undefined). */
export type GuidanceFilters = {
  cropId?: number
  stage?: CropStage
  topic?: GuidanceTopic
  /** Only advice tagged for this district (ATC-043) */
  districtId?: number
}

/** Articles per page. The server allows 1 to 100. */
export const PAGE_SIZE = 20

export const guidanceKeys = {
  all: ['guidance'] as const,
  page: (page: number, filters: GuidanceFilters, language: GuidanceLanguage) =>
    ['guidance', 'list', { page, size: PAGE_SIZE, language, ...filters }] as const,
  article: (id: number) => ['guidance', 'article', id] as const,
  filterOptions: ['guidance', 'filter-options'] as const,
}

/** The screen language as the server names it: "si" -> "SI". Unknown -> Sinhala, the default. */
export function guidanceLanguage(language: string): GuidanceLanguage {
  const code = language.slice(0, 2).toUpperCase()
  return code === 'EN' || code === 'TA' ? code : 'SI'
}

/** The list address with only the filters the user chose. */
export function guidanceListPath(
  page: number,
  filters: GuidanceFilters,
  language: GuidanceLanguage,
): string {
  const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE), language })
  for (const [name, value] of Object.entries(filters)) {
    if (value !== undefined) {
      params.set(name, String(value))
    }
  }
  return `/api/guidance/articles?${params.toString()}`
}

/**
 * One page of published guidance, in the reader's language (or English when an article is not
 * translated yet). While the next page or filter loads, the current list stays on screen.
 */
export function useGuidanceList(
  page: number,
  filters: GuidanceFilters,
  language: GuidanceLanguage,
) {
  return useQuery({
    queryKey: guidanceKeys.page(page, filters, language),
    queryFn: ({ signal }) =>
      api.get<GuidanceList>(guidanceListPath(page, filters, language), signal),
    placeholderData: keepPreviousData,
  })
}

/** One published article with its text. A draft or unknown ID is a 404. */
export function useGuidanceArticle(id: number | undefined) {
  return useQuery({
    queryKey: guidanceKeys.article(id ?? 0),
    queryFn: ({ signal }) => api.get<GuidanceArticle>(`/api/guidance/articles/${id}`, signal),
    enabled: id !== undefined,
  })
}

/** Crops that have published guidance. They change only when guidance is published. */
export function useGuidanceFilterOptions() {
  return useQuery({
    queryKey: guidanceKeys.filterOptions,
    queryFn: ({ signal }) =>
      api.get<GuidanceFilterOptions>('/api/guidance/articles/filter-options', signal),
    staleTime: 5 * 60 * 1000,
  })
}

// ---- Write and review guidance: administrators (ATC-042) and officers (ATC-041) ----

export type AdminGuidanceList = components['schemas']['AdminGuidanceListResponse']
export type AdminGuidanceSummary = components['schemas']['AdminGuidanceSummary']
export type AdminGuidanceArticle = components['schemas']['AdminGuidanceArticleResponse']
export type AdminGuidanceVersion = components['schemas']['AdminGuidanceVersion']
export type GuidanceFormOptions = components['schemas']['GuidanceFormOptionsResponse']
export type ArticleStatus = NonNullable<AdminGuidanceArticle['status']>
export type ArticleType = NonNullable<AdminGuidanceArticle['articleType']>

/** The order an article goes through review: draft, in review, published, archived. */
export const ARTICLE_STATUSES = [
  'DRAFT',
  'IN_REVIEW',
  'PUBLISHED',
  'ARCHIVED',
] as const satisfies readonly ArticleStatus[]

/**
 * Who works on the articles: administrators on all of them, or an officer on their own (ATC-041).
 * The server answers an officer with the same article, only without the reviewers and versions.
 */
export type GuidanceDesk = 'admin' | 'mine'

export const DESK_PATHS: Record<GuidanceDesk, string> = {
  admin: '/api/admin/guidance/articles',
  mine: '/api/guidance/articles/mine',
}

export const deskKeys = {
  all: ['guidance-desk'] as const,
  page: (desk: GuidanceDesk, status: ArticleStatus | undefined, page: number) =>
    ['guidance-desk', desk, 'list', { status, page, size: PAGE_SIZE }] as const,
  article: (desk: GuidanceDesk, id: number) => ['guidance-desk', desk, 'article', id] as const,
  formOptions: (desk: GuidanceDesk) => ['guidance-desk', desk, 'form-options'] as const,
}

/** The list address of a desk, with the status only when one is chosen. */
function deskListPath(desk: GuidanceDesk, status: ArticleStatus | undefined, page: number): string {
  const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) })
  if (status) {
    params.set('status', status)
  }
  return `${DESK_PATHS[desk]}?${params.toString()}`
}

/** Articles in any status (or one status), newest change first. */
export function useDeskList(desk: GuidanceDesk, status: ArticleStatus | undefined, page: number) {
  return useQuery({
    queryKey: deskKeys.page(desk, status, page),
    queryFn: ({ signal }) => api.get<AdminGuidanceList>(deskListPath(desk, status, page), signal),
    placeholderData: keepPreviousData,
  })
}

/** One article in any status, with its text and review details. */
export function useDeskArticle(desk: GuidanceDesk, id: number | undefined) {
  return useQuery({
    queryKey: deskKeys.article(desk, id ?? 0),
    queryFn: ({ signal }) => api.get<AdminGuidanceArticle>(`${DESK_PATHS[desk]}/${id}`, signal),
    enabled: id !== undefined,
  })
}

/** Every crop, for the article form. The list rarely changes. */
export function useGuidanceFormOptions(desk: GuidanceDesk) {
  return useQuery({
    queryKey: deskKeys.formOptions(desk),
    queryFn: ({ signal }) =>
      api.get<GuidanceFormOptions>(`${DESK_PATHS[desk]}/form-options`, signal),
    staleTime: 5 * 60 * 1000,
  })
}
