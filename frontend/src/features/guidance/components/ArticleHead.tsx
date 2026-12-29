import { useTranslation } from 'react-i18next'
import { Badge, PageHeader } from '../../../components/ui'
import type { AdminGuidanceArticle } from '../api/queries'
import { ArticleStatusBadge } from './ArticleStatusBadge'
import { formatSriLankaDay } from './dates'
import styles from './AdminGuidance.module.css'

/**
 * The title, status and tags of an article, when it was saved, published and last approved, and
 * for administrators who wrote it (ATC-041).
 */
export function ArticleHead({ article }: Readonly<{ article: AdminGuidanceArticle }>) {
  const { t } = useTranslation('guidance')
  const facts = [
    article.authorName && t('admin.article.writtenBy', { name: article.authorName }),
    article.updatedAt && t('admin.list.changed', { date: formatSriLankaDay(article.updatedAt) }),
    article.publishedAt && t('list.published', { date: formatSriLankaDay(article.publishedAt) }),
    article.reviewedAt &&
      t('admin.article.reviewed', { date: formatSriLankaDay(article.reviewedAt) }),
  ]
  return (
    <>
      <div lang={article.language?.toLowerCase()}>
        <PageHeader title={article.title ?? ''} />
      </div>
      <div className={styles.badges}>
        {article.status && <ArticleStatusBadge status={article.status} />}
        {article.language && <Badge>{t(`admin.language.${article.language}`)}</Badge>}
        {article.topic && <Badge>{t(`topic.${article.topic}`)}</Badge>}
      </div>
      <p className={styles.meta}>{facts.filter(Boolean).join(' · ')}</p>
    </>
  )
}
