import { useTranslation } from 'react-i18next'
import { Badge } from '../../../components/ui'
import { formatUpdatedAt } from '../../../lib/format'
import { endsToday, isOver } from './offerTime'

type OpenUntilProps = {
  offer: { expiresAt?: string }
  now: Date
}

/** The last moment of an offer, marked when that is today or already over (ATC-067). */
export function OpenUntil({ offer, now }: Readonly<OpenUntilProps>) {
  const { t } = useTranslation('marketplace')
  return (
    // One element, because a table cell on a phone puts its parts next to each other
    <span>
      {formatUpdatedAt(offer.expiresAt ?? '')}{' '}
      {endsToday(offer, now) && <Badge tone="alert">{t('time.today')}</Badge>}
      {isOver(offer, now) && <Badge>{t('time.over')}</Badge>}
    </span>
  )
}
