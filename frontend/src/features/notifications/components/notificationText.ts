import type { TFunction } from 'i18next'
import { formatReportDate, formatRupees, formatUpdatedAt } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import type { Notification } from '../api/notifications'

type NotificationText = { title: string; text?: string }

const WORK = ['PLANTING', 'WATERING', 'FERTILIZER', 'HARVEST', 'OTHER'] as const
const VERIFIED_ROLES = ['FARMER', 'BUYER', 'DEALER', 'OFFICER'] as const
const OFFER_NEWS = [
  'SUBMITTED',
  'UPDATED',
  'WITHDRAWN',
  'ACCEPTED',
  'REJECTED',
  'ENDED',
  'ENDS_TODAY_FARMER',
  'ENDS_TODAY_BUYER',
] as const
const MODERATION_NEWS = [
  'REPORT_REVIEWED',
  'WARNED',
  'LISTING_HIDDEN',
  'LISTING_REMOVED',
  'LISTING_SHOWN_AGAIN',
  'PRODUCT_APPROVED',
  'PRODUCT_REJECTED',
] as const
const GUIDANCE_NEWS = ['PUBLISHED', 'SENT_BACK'] as const
const ORDER_NEWS = [
  'AWAITING_CONFIRMATION',
  'READY_FOR_COLLECTION',
  'FINAL_QUANTITY',
  'COMPLETED',
  'CANCELLED',
] as const
/** An order of farm supplies or an enquiry: news for the dealer (ATC-082) and the farmer (ATC-083) */
const SUPPLY_NEWS = [
  'INPUT_ORDER_RECEIVED',
  'INPUT_ENQUIRY_RECEIVED',
  'INPUT_ORDER_CONFIRMED',
  'INPUT_ORDER_READY',
  'INPUT_ORDER_COMPLETED',
  'INPUT_ORDER_CANCELLED',
  'INPUT_ENQUIRY_COMPLETED',
  'INPUT_ENQUIRY_CANCELLED',
] as const

/**
 * The text of a notification in the user's language, made from its type and params (ATC-085). A
 * type this version of the website does not know yet still gets a text, because the link works.
 */
export function notificationText(
  { type, params = {} }: Notification,
  t: TFunction<'notifications'>,
  language: string,
): NotificationText {
  const crop = nameIn(
    { nameEn: params.cropEn, nameSi: params.cropSi, nameTa: params.cropTa },
    language,
  )
  const withCrop = (text: string) => [crop, text].filter(Boolean).join(' · ')

  switch (type) {
    case 'CROP_REMINDER': {
      const kind = WORK.find((known) => known === params.work) ?? 'OTHER'
      return {
        title: t('CROP_REMINDER.title', { work: params.title ?? t(`CROP_REMINDER.work.${kind}`) }),
        text: [crop, params.dueAt && formatUpdatedAt(params.dueAt)].filter(Boolean).join(' · '),
      }
    }
    case 'VERIFICATION_RESULT': {
      const role = VERIFIED_ROLES.find((known) => known === params.role) ?? 'BUYER'
      if (params.result === 'APPROVED') {
        return { title: t(`VERIFICATION_RESULT.approved.${role}`) }
      }
      return {
        title:
          params.result === 'REMOVED'
            ? t(`VERIFICATION_RESULT.removed.${role}`)
            : t('VERIFICATION_RESULT.rejected'),
        text: params.reason && t('VERIFICATION_RESULT.reason', { reason: params.reason }),
      }
    }
    case 'OFFER_UPDATE': {
      const news = OFFER_NEWS.find((known) => known === params.result)
      if (!news) return { title: t('OFFER_UPDATE.title'), text: t('open') }
      return {
        title: t(`OFFER_UPDATE.news.${news}.title`),
        text: withCrop(t(`OFFER_UPDATE.news.${news}.text`)),
      }
    }
    case 'ORDER_STATUS': {
      const supplies = SUPPLY_NEWS.find((known) => known === params.result)
      if (supplies) {
        return {
          title: t(`ORDER_STATUS.news.${supplies}.title`),
          text: [
            params.dealer ?? params.product,
            params.reason ?? t(`ORDER_STATUS.news.${supplies}.text`),
          ]
            .filter(Boolean)
            .join(' · '),
        }
      }
      const news = ORDER_NEWS.find((known) => known === params.result)
      if (!news) return { title: t('ORDER_STATUS.title'), text: t('open') }
      return {
        title: t(`ORDER_STATUS.news.${news}.title`),
        text: withCrop(t(`ORDER_STATUS.news.${news}.text`)),
      }
    }
    case 'MODERATION': {
      const news = MODERATION_NEWS.find((known) => known === params.result)
      if (!news) return { title: t('other'), text: t('open') }
      return {
        title: t(`MODERATION.${news}.title`),
        // About a listing or about a product of a dealer
        text: [params.product, withCrop(params.reason ?? t(`MODERATION.${news}.text`))]
          .filter(Boolean)
          .join(' · '),
      }
    }
    case 'WEATHER_ALERT': {
      const risk = nameIn(
        { nameEn: params.riskEn, nameSi: params.riskSi, nameTa: params.riskTa },
        language,
      )
      if (!risk || !params.date) return { title: t('WEATHER_ALERT.title'), text: t('open') }
      const more = Number(params.moreCrops) || 0
      const crops = more > 0 ? t('WEATHER_ALERT.moreCrops', { crop, count: more }) : crop
      return {
        // With the day and not "today": the message is still in the list next week
        title: `${risk}: ${formatReportDate(params.date)}`,
        text: [params.farm, crops].filter(Boolean).join(' · '),
      }
    }
    case 'PRICE_ALERT': {
      if (!crop || !params.price || !params.reportDate) {
        return { title: t('PRICE_ALERT.title'), text: t('open') }
      }
      const unit = nameIn(
        { nameEn: params.unitEn, nameSi: params.unitSi, nameTa: params.unitTa },
        language,
      )
      const report = [
        t('PRICE_ALERT.price', { price: formatRupees(Number(params.price)), unit }),
        params.variety,
        params.market,
        formatReportDate(params.reportDate),
      ]
      return {
        title: t('PRICE_ALERT.reached', { crop }),
        text: t(params.direction === 'AT_OR_BELOW' ? 'PRICE_ALERT.orLess' : 'PRICE_ALERT.orMore', {
          report: report.filter(Boolean).join(' · '),
          target: formatRupees(Number(params.target)),
        }),
      }
    }
    case 'GUIDANCE_REVIEW': {
      const news = GUIDANCE_NEWS.find((known) => known === params.result)
      if (!news) return { title: t('other'), text: t('open') }
      return {
        title: t(`GUIDANCE_REVIEW.${news}`),
        text: [params.title, params.reason].filter(Boolean).join(' · '),
      }
    }
    default:
      return { title: t('other'), text: t('open') }
  }
}
