// Form rules for writing and reviewing guidance (ATC-042). The same rules as the server, so most
// mistakes are shown before anything is sent. Each message is a key in guidance.json
// (admin.errors.*), so the form shows it in the admin's language.
import { z } from 'zod'
import type { CorrectGuidanceArticle, SaveGuidanceArticle } from '../api/mutations'
import type { ArticleType, CropStage, GuidanceLanguage, GuidanceTopic } from '../api/queries'

export type GuidanceErrorKey =
  | 'typeRequired'
  | 'topicRequired'
  | 'languageRequired'
  | 'titleRequired'
  | 'titleTooLong'
  | 'bodyRequired'
  | 'bodyTooLong'
  | 'sourceRequired'
  | 'sourceTooLong'
  | 'linkInvalid'
  | 'linkTooLong'
  | 'dateFuture'
  | 'reasonRequired'
  | 'reasonTooLong'
  | 'safetyCheckRequired'
  | 'serverInvalid'

const message = (key: GuidanceErrorKey) => ({ message: key })

/** Same limits as the server (SaveGuidanceArticleRequest, GuidanceLimits). */
export const LIMITS = { title: 200, body: 20_000, source: 150, link: 500, reason: 500 }

/** Empty, or a web address: the same rule as the server and the database. */
const WEB_LINK = /^https?:\/\/\S+$/

const reason = z
  .string()
  .trim()
  .min(1, message('reasonRequired'))
  .max(LIMITS.reason, message('reasonTooLong'))

/** Why an article is sent back to draft, or archived. */
export const reasonSchema = z.object({ reason })

export type ReasonValues = z.infer<typeof reasonSchema>

const title = z
  .string()
  .trim()
  .min(1, message('titleRequired'))
  .max(LIMITS.title, message('titleTooLong'))

const body = z
  .string()
  .trim()
  .min(1, message('bodyRequired'))
  .max(LIMITS.body, message('bodyTooLong'))

/** The text of an article in another language (ATC-046); everything else is copied. */
export const translationSchema = z.object({ title, body })

export type TranslationValues = z.infer<typeof translationSchema>

type ArticleSchemaOptions = {
  /** Today in Sri Lanka ("2026-11-25"): the source date cannot be later */
  today: string
  /** A published article keeps its source, so a correction needs one */
  sourceRequired: boolean
  /** A correction of published guidance needs a reason */
  reasonRequired: boolean
}

/**
 * The fields of the article form, as text (select boxes give "" for "none"). The source may be
 * left out in a draft; the server asks for it before review.
 */
export function guidanceArticleSchema({
  today,
  sourceRequired,
  reasonRequired,
}: ArticleSchemaOptions) {
  return z.object({
    articleType: z.string().min(1, message('typeRequired')),
    cropId: z.string(),
    cropStage: z.string(),
    topic: z.string().min(1, message('topicRequired')),
    language: z.string().min(1, message('languageRequired')),
    title,
    body,
    sourceName: z
      .string()
      .trim()
      .max(LIMITS.source, message('sourceTooLong'))
      .refine((value) => !sourceRequired || value.length > 0, message('sourceRequired')),
    sourceUrl: z
      .string()
      .trim()
      .max(LIMITS.link, message('linkTooLong'))
      .refine((value) => value === '' || WEB_LINK.test(value), message('linkInvalid')),
    sourcePublishedOn: z
      .string()
      .refine((date) => date === '' || date <= today, message('dateFuture')),
    // Checkbox values of the districts the advice is for (ATC-043); none = not for one area
    districtIds: z.array(z.string()),
    // Tell farmers to contact an officer (ATC-044)
    officerAdvised: z.boolean(),
    // A fluent Sinhala speaker checked the safety wording (ATC-046). The form asks when needed
    safetyWordingChecked: z.boolean(),
    reason: reasonRequired ? reason : z.string(),
  })
}

export type GuidanceArticleValues = z.infer<ReturnType<typeof guidanceArticleSchema>>

/** The form as the server takes it: empty choices and text become null. */
export function toSaveRequest(values: GuidanceArticleValues): SaveGuidanceArticle {
  return {
    articleType: values.articleType as ArticleType,
    cropId: values.cropId ? Number(values.cropId) : null,
    cropStage: (values.cropStage || null) as CropStage | null,
    topic: values.topic as GuidanceTopic,
    language: values.language as GuidanceLanguage,
    title: values.title,
    body: values.body,
    sourceName: values.sourceName || null,
    sourceUrl: values.sourceUrl || null,
    sourcePublishedOn: values.sourcePublishedOn || null,
    districtIds: values.districtIds.map(Number),
    officerAdvised: values.officerAdvised,
  }
}

/** A correction of published guidance: the same fields without the language, and the reason. */
export function toCorrectRequest(values: GuidanceArticleValues): CorrectGuidanceArticle {
  return {
    articleType: values.articleType as ArticleType,
    cropId: values.cropId ? Number(values.cropId) : null,
    cropStage: (values.cropStage || null) as CropStage | null,
    topic: values.topic as GuidanceTopic,
    title: values.title,
    body: values.body,
    sourceName: values.sourceName,
    sourceUrl: values.sourceUrl || null,
    sourcePublishedOn: values.sourcePublishedOn || null,
    districtIds: values.districtIds.map(Number),
    officerAdvised: values.officerAdvised,
    reason: values.reason,
    safetyWordingChecked: values.safetyWordingChecked || null,
  }
}
