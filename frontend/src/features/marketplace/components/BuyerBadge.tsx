import { useTranslation } from 'react-i18next'
import { Badge } from '../../../components/ui'

/** Whether an administrator has verified the buyer of an offer. Only the server says so (ATC-091). */
export function BuyerBadge({ verified }: Readonly<{ verified: boolean | undefined }>) {
  const { t } = useTranslation('marketplace')
  return (
    <Badge tone={verified ? 'green' : 'neutral'}>
      {t(verified ? 'details.verified' : 'details.notVerified')}
    </Badge>
  )
}
