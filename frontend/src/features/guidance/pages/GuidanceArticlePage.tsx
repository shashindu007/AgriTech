import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Badge, Button, Card, PageHeader, Tile } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { isNoAccess } from '../../../lib/queryProblems'
import { guidanceLanguage, useGuidanceArticle } from '../api/queries'
import { formatSriLankaDay } from '../components/dates'
import { DistrictBadge } from '../components/DistrictBadge'
import { GuidanceStatus } from '../components/GuidanceStatus'
import { OfficerAdvice } from '../components/OfficerAdvice'
import { stepsOf } from '../components/steps'
import styles from './GuidancePages.module.css'

/** The ID in the address, or undefined when it is not a whole number from 1. */
function readId(value: string | undefined): number | undefined {
  return value !== undefined && /^\d{1,18}$/.test(value) && Number(value) >= 1
    ? Number(value)
    : undefined
}

/**
 * The website a source link goes to ("www.doa.gov.lk"), so the farmer sees where it leads
 * before tapping it. Undefined when there is no link, or it is not a web address (the server
 * allows only http and https; this is a second check).
 */
function hostOf(url: string | null | undefined): string | undefined {
  if (!url) {
    return undefined
  }
  try {
    const parsed = new URL(url)
    return parsed.protocol === 'https:' || parsed.protocol === 'http:' ? parsed.host : undefined
  } catch {
    return undefined
  }
}

/**
 * One published guidance article (ATC-039): its step-by-step text, and where the advice comes
 * from (ATC-040): the source, the source's date (or that it is not known), the publish date,
 * the update date when it was corrected after publishing, and the website of the original. High-risk
 * articles first tell the farmer to contact an officer (ATC-044). When it is published in
 * another language too, a button opens that version (ATC-046).
 */
export function GuidanceArticlePage() {
  const { t, i18n } = useTranslation('guidance')
  const navigate = useNavigate()
  const id = readId(useParams().id)
  const article = useGuidanceArticle(id)

  const back = (
    <Link to="/guidance" className={styles.back}>
      {t('article.back')}
    </Link>
  )

  const notFound =
    id === undefined || (article.error instanceof ApiError && article.error.status === 404)
  if (notFound) {
    return (
      <div className={styles.page}>
        {back}
        <Alert tone="warning" title={t('article.notFoundTitle')}>
          {t('article.notFoundText')}
        </Alert>
      </div>
    )
  }

  if (!article.data || isNoAccess(article.error)) {
    return (
      <div className={styles.page}>
        {back}
        <GuidanceStatus
          pending={article.isPending}
          error={article.error}
          onRetry={() => void article.refetch()}
        />
      </div>
    )
  }

  const data = article.data
  const crop = data.crop
    ? (i18n.language === 'si' && data.crop.nameSi) || data.crop.nameEn
    : t('list.allCrops')
  // Only published versions are sent, so a button never leads to a draft
  const otherVersions = (data.versions ?? []).filter((version) => version.id !== data.id)
  // The server falls back EN, then SI, then TA, so name the language the article is really in.
  // Not when the farmer can open it in the screen's language: then it is translated.
  const screenLanguage = guidanceLanguage(i18n.language)
  const otherLanguage =
    data.language &&
    data.language !== screenLanguage &&
    !otherVersions.some((version) => version.language === screenLanguage)
      ? data.language
      : undefined
  const steps = stepsOf(data.body)
  const sourceHost = hostOf(data.source?.url)

  return (
    <article className={styles.page}>
      {back}
      <OldDataNotice queries={[article]} />
      <div lang={data.language?.toLowerCase()}>
        <PageHeader title={data.title ?? ''} />
      </div>
      <div className={styles.badges}>
        {data.topic && <Badge tone="green">{t(`topic.${data.topic}`)}</Badge>}
        {data.cropStage && (
          <Badge>{t('list.stage', { stage: t(`stage.${data.cropStage}`) })}</Badge>
        )}
        <Badge>{crop}</Badge>
        <DistrictBadge districts={data.districts} showAll />
        {data.articleType && <Badge>{t(`type.${data.articleType}`)}</Badge>}
      </div>

      {otherVersions.length > 0 && (
        <div className={styles.badges}>
          {otherVersions.map(
            ({ id: versionId, language }) =>
              language && (
                <Button
                  key={versionId}
                  variant="secondary"
                  lang={language.toLowerCase()}
                  onClick={() => void navigate(`/guidance/${versionId}`)}
                >
                  {t(`article.readIn.${language}`)}
                </Button>
              ),
          )}
        </div>
      )}

      {otherLanguage && (
        <Alert tone="warning" title={t(`article.onlyInTitle.${otherLanguage}`)}>
          {t(`article.onlyInText.${otherLanguage}`)}
        </Alert>
      )}

      {data.contactOfficer && <OfficerAdvice about="article" />}

      <Card>
        <ol
          className={styles.steps}
          aria-label={t('article.stepsLabel')}
          lang={data.language?.toLowerCase()}
        >
          {steps.map((step, index) => (
            // Steps have no ID of their own; their place in the list is what they are
            <li key={index}>
              <Tile className={styles.step}>
                <span className={styles.number} aria-hidden="true">
                  {index + 1}
                </span>
                <span>{step}</span>
              </Tile>
            </li>
          ))}
        </ol>
      </Card>

      <Card title={t('article.sourceTitle')}>
        <p className={styles.reviewed}>{t('article.reviewedNote')}</p>
        <dl className={styles.source}>
          <div>
            <dt>{t('article.sourceName')}</dt>
            <dd>{data.source?.name}</dd>
          </div>
          <div>
            <dt>{t('article.sourceDate')}</dt>
            {/* A missing date is said out loud, so the farmer knows it is unknown, not hidden */}
            {data.source?.publishedOn ? (
              <dd>{formatReportDate(data.source.publishedOn)}</dd>
            ) : (
              <dd className={styles.missing}>{t('article.sourceDateMissing')}</dd>
            )}
          </div>
          {data.publishedAt && (
            <div>
              <dt>{t('article.published')}</dt>
              <dd>{formatSriLankaDay(data.publishedAt)}</dd>
            </div>
          )}
          {data.updatedAt && (
            <div>
              <dt>{t('article.updated')}</dt>
              <dd>{formatSriLankaDay(data.updatedAt)}</dd>
            </div>
          )}
        </dl>
        {sourceHost && (
          <a
            href={data.source?.url ?? undefined}
            target="_blank"
            rel="noopener noreferrer"
            className={styles.back}
          >
            {t('article.sourceLink', { host: sourceHost })}
          </a>
        )}
      </Card>
    </article>
  )
}
