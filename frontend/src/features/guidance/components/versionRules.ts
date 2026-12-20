// Rules about the language versions of one article (ATC-046). The server decides; these are the
// same rules, so the screen can ask for the safety check in time and explain a refusal in the
// admin's language.
import type { SaveGuidanceArticle } from '../api/mutations'
import type {
  AdminGuidanceArticle,
  AdminGuidanceVersion,
  GuidanceLanguage,
  GuidanceTopic,
} from '../api/queries'

/** Languages an admin can add a version in: the ones farmers can choose in Release 1. */
const VERSION_LANGUAGES = ['SI', 'EN'] as const satisfies readonly GuidanceLanguage[]

/** The version in a language. An archived one does not count: a new one can take its place. */
export function currentVersion(
  article: AdminGuidanceArticle,
  language: GuidanceLanguage,
): AdminGuidanceVersion | undefined {
  return article.versions?.find(
    (version) => version.language === language && version.status !== 'ARCHIVED',
  )
}

/** Languages this article can still be added in. An archived article cannot be translated. */
export function missingLanguages(article: AdminGuidanceArticle): GuidanceLanguage[] {
  return article.status === 'ARCHIVED'
    ? []
    : VERSION_LANGUAGES.filter(
        (language) => language !== article.language && !currentVersion(article, language),
      )
}

type SafetyTags = { topic?: string; officerAdvised?: boolean }

/** Whether farmers are told to contact an officer (ATC-044): then it is a safety article. */
export function isSafetyArticle(
  { topic, officerAdvised }: SafetyTags,
  officerTopics: readonly GuidanceTopic[],
): boolean {
  return Boolean(officerAdvised) || officerTopics.some((officerTopic) => officerTopic === topic)
}

/**
 * Whether a correction needs the Sinhala safety wording checked: the Sinhala safety text is
 * changed or was never checked, or the new tags make the published Sinhala version a safety
 * article. The server has the last word, as only it knows when the other version was checked.
 */
export function correctionNeedsCheck(
  article: AdminGuidanceArticle,
  next: SafetyTags & { title?: string; body?: string },
  officerTopics: readonly GuidanceTopic[],
): boolean {
  if (!isSafetyArticle(next, officerTopics)) {
    return false
  }
  if (article.language === 'SI') {
    const sameWording =
      next.title?.trim() === article.title?.trim() && next.body?.trim() === article.body?.trim()
    return !sameWording || !article.safetyCheckedAt
  }
  return (
    currentVersion(article, 'SI')?.status === 'PUBLISHED' &&
    !isSafetyArticle(article, officerTopics)
  )
}

/** Why a step is refused because of another version, and which version that is. */
export type VersionConflict = {
  reason: 'languageTaken' | 'tagsShared'
  version: AdminGuidanceVersion
}

function sameTags(article: AdminGuidanceArticle, next: SaveGuidanceArticle): boolean {
  const ids = (districts: readonly number[] | null | undefined) =>
    [...(districts ?? [])].sort((a, b) => a - b).join()
  return (
    article.articleType === next.articleType &&
    (article.crop?.id ?? null) === (next.cropId ?? null) &&
    (article.cropStage ?? null) === (next.cropStage ?? null) &&
    article.topic === next.topic &&
    Boolean(article.officerAdvised) === next.officerAdvised &&
    ids(article.districtIds) === ids(next.districtIds)
  )
}

/**
 * Why the server refused to save a draft. Undefined when it is not about another version that
 * this screen knows of; the server's own sentence is shown then.
 */
export function draftConflict(
  article: AdminGuidanceArticle,
  next: SaveGuidanceArticle,
): VersionConflict | undefined {
  const taken =
    next.language === article.language ? undefined : currentVersion(article, next.language)
  if (taken) {
    return { reason: 'languageTaken', version: taken }
  }
  const published = article.versions?.find(
    (version) => version.id !== article.id && version.status === 'PUBLISHED',
  )
  return published && !sameTags(article, next)
    ? { reason: 'tagsShared', version: published }
    : undefined
}
