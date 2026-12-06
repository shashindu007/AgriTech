import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Badge, Button, Card, PageHeader, Tile } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { guidanceLanguage, useGuidanceArticle } from '../api/queries'
import { formatPublishedDay } from '../components/dates'
import styles from './GuidancePages.module.css'

/** The ID in the address, or undefined when it is not a whole number from 1. */
function readId(value: string | undefined): number | undefined {
  return value !== undefined && /^\d{1,18}$/.test(value) && Number(value) >= 1
    ? Number(value)
    : undefined
}

/** The text split into steps: one step per non-empty line. */
function stepsOf(body: string | undefined): string[] {
  return (body ?? '')
    .split('\n')
    .map((line) => line.trim())
    .filter(Boolean)
}

/**
 * One published guidance article (ATC-039): its step-by-step text, and where the advice comes
 * from, with the source's date and the publish date (ATC-040).
 */
export function GuidanceArticlePage() {
  const { t, i18n } = useTranslation('guidance')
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

  if (article.isPending) {
    return (
      <div className={styles.page}>
        {back}
        <p role="status" className={styles.loading}>
          {t('state.loading')}
        </p>
      </div>
    )
  }

  if (article.isError) {
    const noAccess =
      article.error instanceof ApiError &&
      (article.error.status === 401 || article.error.status === 403)
    return (
      <div className={styles.page}>
        {back}
        <div className={styles.error}>
          <Alert tone="error" title={t(noAccess ? 'state.noAccessTitle' : 'state.errorTitle')}>
            {t(noAccess ? 'state.noAccessText' : 'state.errorText')}
          </Alert>
          {!noAccess && (
            <Button variant="secondary" onClick={() => void article.refetch()}>
              {t('state.retry')}
            </Button>
          )}
        </div>
      </div>
    )
  }

  const data = article.data
  const crop = data.crop
    ? (i18n.language === 'si' && data.crop.nameSi) || data.crop.nameEn
    : t('list.allCrops')
  const notTranslated = data.language !== guidanceLanguage(i18n.language)
  const steps = stepsOf(data.body)

  return (
    <article className={styles.page}>
      {back}
      <div lang={data.language?.toLowerCase()}>
        <PageHeader title={data.title ?? ''} />
      </div>
      <div className={styles.badges}>
        {data.topic && <Badge tone="green">{t(`topic.${data.topic}`)}</Badge>}
        {data.cropStage && (
          <Badge>{t('list.stage', { stage: t(`stage.${data.cropStage}`) })}</Badge>
        )}
        <Badge>{crop}</Badge>
        {data.articleType && <Badge>{t(`type.${data.articleType}`)}</Badge>}
      </div>

      {notTranslated && (
        <Alert tone="warning" title={t('article.inEnglishTitle')}>
          {t('article.inEnglishText')}
        </Alert>
      )}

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
        <dl className={styles.source}>
          <div>
            <dt>{t('article.sourceName')}</dt>
            <dd>{data.source?.name}</dd>
          </div>
          {data.source?.publishedOn && (
            <div>
              <dt>{t('article.sourceDate')}</dt>
              <dd>{formatReportDate(data.source.publishedOn)}</dd>
            </div>
          )}
          {data.publishedAt && (
            <div>
              <dt>{t('article.published')}</dt>
              <dd>{formatPublishedDay(data.publishedAt)}</dd>
            </div>
          )}
        </dl>
        {data.source?.url && (
          <a
            href={data.source.url}
            target="_blank"
            rel="noopener noreferrer"
            className={styles.back}
          >
            {t('article.sourceLink')}
          </a>
        )}
      </Card>
    </article>
  )
}
