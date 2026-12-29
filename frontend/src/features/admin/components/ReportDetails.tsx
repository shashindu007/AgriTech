import { useTranslation } from 'react-i18next'
import { formatRupees } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { ReportedListing, ReportedUser } from '../api/moderationQueries'
import { EnlargeablePhotos } from './EnlargeablePhotos'
import { listingName } from './listingName'
import styles from './Verification.module.css'

const ROLES = ['FARMER', 'BUYER', 'DEALER', 'OFFICER', 'ADMIN'] as const
const LISTING_STATUSES = [
  'DRAFT',
  'ACTIVE',
  'PAUSED',
  'SOLD_OUT',
  'CLOSED',
  'HIDDEN',
  'REMOVED',
] as const

type ReportDetailsProps = { user?: ReportedUser | null; listing?: ReportedListing | null }

/** What an administrator needs to know about the reported user and listing. */
export function ReportDetails({ user, listing }: Readonly<ReportDetailsProps>) {
  const { t, i18n } = useTranslation(['admin', 'marketplace'])
  const unit = nameIn(listing?.unit, i18n.language)
  const status = LISTING_STATUSES.find((known) => known === listing?.status)
  const photoIds = listing?.photoIds ?? []
  const roles = ROLES.filter((role) => user?.roles?.includes(role))

  const details = [
    listing && {
      label: t('moderation.field.listing'),
      value: `${listingName(listing, i18n.language)} (${nameIn(listing.district, i18n.language)})`,
    },
    listing && {
      label: t('moderation.field.left'),
      value: `${formatQuantity(listing.quantityAvailable ?? 0)} ${unit}`,
    },
    listing?.askingPricePerUnit != null && {
      label: t('moderation.field.price'),
      value: `${formatRupees(listing.askingPricePerUnit)} / ${unit}`,
    },
    status && {
      label: t('moderation.field.status'),
      value: t(`status.${status}`, { ns: 'marketplace' }),
    },
    user && { label: t('moderation.field.user'), value: user.fullName },
    user?.email && { label: t('moderation.field.email'), value: user.email },
    roles.length > 0 && {
      label: t('moderation.field.roles'),
      value: roles.map((role) => t(`moderation.role.${role}`)).join(', '),
    },
    user && { label: t('moderation.field.warnings'), value: user.warnings ?? 0 },
    user && { label: t('moderation.field.openOrders'), value: user.openOrders ?? 0 },
  ].filter((detail) => !!detail)

  return (
    <>
      <dl className={styles.details}>
        {details.map(({ label, value }) => (
          <div key={label}>
            <dt>{label}</dt>
            <dd>{value}</dd>
          </div>
        ))}
      </dl>
      {photoIds.length > 0 && (
        <EnlargeablePhotos
          label={t('moderation.photos')}
          fileIds={photoIds}
          alt={(number) =>
            t('photos.alt', {
              ns: 'marketplace',
              number,
              crop: nameIn(listing?.crop, i18n.language),
            })
          }
        />
      )}
    </>
  )
}
