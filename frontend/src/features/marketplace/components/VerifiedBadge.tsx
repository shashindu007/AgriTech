import { useTranslation } from 'react-i18next'
import { Badge } from '../../../components/ui'

/**
 * Whether an administrator has verified the other side: the seller of a listing (ATC-060) or the
 * buyer of an offer (ATC-091). Only the server says so.
 */
export function VerifiedBadge({ verified }: Readonly<{ verified: boolean | undefined }>) {
  const { t } = useTranslation('marketplace')
  return (
    <Badge tone={verified ? 'green' : 'neutral'}>
      {t(verified ? 'details.verified' : 'details.notVerified')}
    </Badge>
  )
}
