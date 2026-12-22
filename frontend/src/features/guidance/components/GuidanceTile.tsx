import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Badge } from '../../../components/ui'
import { guidanceLanguage, type GuidanceSummary } from '../api/queries'
import { formatSriLankaDay } from './dates'
import { DistrictBadge } from './DistrictBadge'
import { LanguagesBadge } from './LanguagesBadge'
import styles from './GuidanceTile.module.css'

/**
 * One published article in the list: a tile you tap to read it. Topic, stage and crop are
 * written out, and the source and publish date are always shown, with the update date when it
 * was corrected after publishing (ATC-040). An article that is not in the screen's language
 * names the language it is in, so it is never shown as if it were translated. Every language it
 * can be read in is listed (ATC-046).
 */
export function GuidanceTile({ article }: Readonly<{ article: GuidanceSummary }>) {
  const { t, i18n } = useTranslation('guidance')
  const crop = article.crop
    ? (i18n.language === 'si' && article.crop.nameSi) || article.crop.nameEn
    : t('list.allCrops')
  // The server falls back EN, then SI, then TA, so name the language the article is really in
  const otherLanguage =
    article.language && article.language !== guidanceLanguage(i18n.language)
      ? article.language
      : undefined

  return (
    <li>
      <Link to={`/guidance/${article.id}`} className={styles.tile}>
        <span className={styles.badges}>
          {article.topic && <Badge tone="green">{t(`topic.${article.topic}`)}</Badge>}
          {article.cropStage && (
            <Badge>{t('list.stage', { stage: t(`stage.${article.cropStage}`) })}</Badge>
          )}
          <Badge>{crop}</Badge>
          <DistrictBadge districts={article.districts} />
          {article.contactOfficer && <Badge tone="alert">{t('officer.badge')}</Badge>}
          <LanguagesBadge languages={article.languages} />
          {otherLanguage && <Badge tone="alert">{t(`list.onlyIn.${otherLanguage}`)}</Badge>}
        </span>
        <span className={styles.title} lang={article.language?.toLowerCase()}>
          {article.title}
        </span>
        <span className={styles.meta}>
          {t('list.source', { name: article.source?.name ?? '' })}
          {article.publishedAt &&
            ` · ${t('list.published', { date: formatSriLankaDay(article.publishedAt) })}`}
          {article.updatedAt &&
            ` · ${t('list.updated', { date: formatSriLankaDay(article.updatedAt) })}`}
        </span>
      </Link>
    </li>
  )
}
