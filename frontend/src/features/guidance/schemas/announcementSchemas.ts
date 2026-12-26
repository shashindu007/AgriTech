// Form rules for announcements (ATC-095). The same rules as the server, so most mistakes are shown
// before anything is sent. Each message is a key in announcements.json (errors.*).
import { z } from 'zod'
import type { AudienceRole, CorrectedAnnouncement, NewAnnouncement } from '../api/announcements'

export type AnnouncementErrorKey =
  | 'titleRequired'
  | 'titleTooLong'
  | 'textRequired'
  | 'textTooLong'
  | 'dayRequired'
  | 'startPast'
  | 'endBeforeStart'
  | 'endPast'
  | 'tooLong'
  | 'reasonRequired'
  | 'reasonTooLong'
  | 'serverInvalid'

const message = (key: AnnouncementErrorKey) => ({ message: key })

export const AUDIENCE_ROLES = [
  'FARMER',
  'BUYER',
  'DEALER',
  'OFFICER',
] as const satisfies readonly AudienceRole[]

const title = z.string().trim().min(1, message('titleRequired')).max(200, message('titleTooLong'))
const text = z.string().trim().min(1, message('textRequired')).max(4000, message('textTooLong'))
const day = z.string().min(1, message('dayRequired'))
const reason = z
  .string()
  .trim()
  .min(1, message('reasonRequired'))
  .max(500, message('reasonTooLong'))

/** The same day one year later, as text: "2026-12-25" -> "2027-12-25" */
const aYearAfter = (date: string) => `${Number(date.slice(0, 4)) + 1}${date.slice(4)}`

/**
 * @param today today in Sri Lanka ("2026-12-25"); ISO dates sort as text in date order
 * @param savedStart the first day of the announcement that is corrected, which may be past.
 * A correction needs a reason, a new announcement does not.
 */
export function announcementSchema(today: string, savedStart?: string) {
  return z
    .object({
      titleEn: title,
      titleSi: title,
      textEn: text,
      textSi: text,
      role: z.enum(['', ...AUDIENCE_ROLES]),
      districtIds: z.array(z.string()),
      startsOn: day.refine(
        (start) => start === '' || start >= today || start === savedStart,
        message('startPast'),
      ),
      endsOn: day,
      reason: savedStart === undefined ? z.string() : reason,
    })
    .superRefine(({ startsOn, endsOn }, context) => {
      // An empty day already has its own message
      if (!startsOn || !endsOn) return
      const wrong = (key: AnnouncementErrorKey) =>
        context.addIssue({ code: 'custom', path: ['endsOn'], message: key })
      if (endsOn < startsOn) wrong('endBeforeStart')
      else if (endsOn < today) wrong('endPast')
      else if (endsOn > aYearAfter(startsOn)) wrong('tooLong')
    })
}

export type AnnouncementValues = z.infer<ReturnType<typeof announcementSchema>>

/** The checked form as the server wants it. */
export function toNewAnnouncement(values: AnnouncementValues): NewAnnouncement {
  return {
    titleEn: values.titleEn,
    titleSi: values.titleSi,
    textEn: values.textEn,
    textSi: values.textSi,
    role: values.role || null,
    districtIds: values.districtIds.map(Number),
    startsOn: values.startsOn,
    endsOn: values.endsOn,
  }
}

/** @param version the version of the announcement that was opened, not a newer one */
export function toCorrectedAnnouncement(
  values: AnnouncementValues,
  version: number,
): CorrectedAnnouncement {
  return { ...toNewAnnouncement(values), version, reason: values.reason }
}
