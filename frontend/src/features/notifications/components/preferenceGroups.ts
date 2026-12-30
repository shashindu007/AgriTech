import { hasAnyRole, type Role, type SessionUser } from '../../../stores/session'

/**
 * What can be switched on and off (ATC-086), and who gets it. Only what the app really sends is
 * here: add a new type when it is connected (docs/notifications.md).
 */
const GROUPS = [
  { name: 'farm', roles: ['FARMER'], types: ['CROP_REMINDER', 'WEATHER_ALERT', 'PRICE_ALERT'] },
  { name: 'trade', roles: ['FARMER', 'BUYER'], types: ['OFFER_UPDATE', 'ORDER_STATUS'] },
  { name: 'advice', roles: ['OFFICER'], types: ['GUIDANCE_REVIEW'] },
] as const satisfies readonly { name: string; roles: readonly Role[]; types: readonly string[] }[]

/**
 * News about the user's own account, for everybody. The server never lets anybody switch it off in
 * the app; only the email is a choice (ATC-087).
 */
const ACCOUNT = { name: 'account', types: ['VERIFICATION_RESULT', 'MODERATION'] } as const

export type ChoiceType = (typeof GROUPS)[number]['types'][number] | (typeof ACCOUNT.types)[number]

export const isAlwaysOn = (type: ChoiceType) => ACCOUNT.types.some((always) => always === type)

/** The choices that make sense for this user: a buyer has no farm work. */
export function groupsFor(user: SessionUser | null) {
  return [...GROUPS.filter((group) => hasAnyRole(user, group.roles)), ACCOUNT]
}
