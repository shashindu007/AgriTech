import { useTranslation } from 'react-i18next'
import { Card } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import type { AdminGuidanceArticle, GuidanceFormOptions } from '../api/queries'
import { DistrictBadge } from './DistrictBadge'
import { OfficerAdvice } from './OfficerAdvice'
import { stepsOf } from './steps'
import { isSafetyArticle } from './versionRules'
import styles from './AdminGuidance.module.css'

type ArticlePreviewProps = {
  article: AdminGuidanceArticle
  /** Names the districts, and says which topics send farmers to an officer (ATC-044) */
  options?: GuidanceFormOptions
}

/** The steps and source as farmers will see them, to check before publishing. */
export function ArticlePreview({ article, options }: Readonly<ArticlePreviewProps>) {
  const { t } = useTranslation('guidance')
  const districts = (options?.districts ?? []).filter(
    (district) => district.id !== undefined && article.districtIds?.includes(district.id),
  )
  return (
    <Card title={t('admin.article.previewTitle')}>
      {districts.length > 0 && (
        <div className={styles.badges}>
          <DistrictBadge districts={districts} showAll />
        </div>
      )}
      {isSafetyArticle(article, options?.officerTopics ?? []) && <OfficerAdvice about="article" />}
      <ol
        className={styles.steps}
        aria-label={t('article.stepsLabel')}
        lang={article.language?.toLowerCase()}
      >
        {stepsOf(article.body).map((line, index) => (
          // Steps have no ID of their own; their place in the list is what they are
          <li key={index}>{line}</li>
        ))}
      </ol>
      <p className={styles.meta}>
        {t('list.source', { name: article.sourceName ?? t('admin.list.noSource') })}
        {article.sourcePublishedOn && ` · ${formatReportDate(article.sourcePublishedOn)}`}
        {article.sourceUrl && ` · ${article.sourceUrl}`}
      </p>
    </Card>
  )
}
