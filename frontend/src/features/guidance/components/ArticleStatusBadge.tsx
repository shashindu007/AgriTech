import { useTranslation } from 'react-i18next'
import { Badge } from '../../../components/ui'
import type { ArticleStatus } from '../api/queries'

const tones = {
  DRAFT: 'neutral',
  IN_REVIEW: 'alert',
  PUBLISHED: 'green',
  ARCHIVED: 'neutral',
} as const satisfies Record<ArticleStatus, 'neutral' | 'alert' | 'green'>

/** Where an article is in review (ATC-042), as a word, never by colour alone. */
export function ArticleStatusBadge({ status }: Readonly<{ status: ArticleStatus }>) {
  const { t } = useTranslation('guidance')
  return <Badge tone={tones[status]}>{t(`admin.status.${status}`)}</Badge>
}
