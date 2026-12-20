import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Badge, Button, Card, PageHeader } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import {
  useCorrectGuidanceArticle,
  useCreateGuidanceArticle,
  useGuidanceAction,
  useUpdateGuidanceArticle,
  type GuidanceAction,
} from '../api/mutations'
import {
  useAdminGuidanceArticle,
  useGuidanceFormOptions,
  type AdminGuidanceArticle,
} from '../api/queries'
import { ActionError } from '../components/ActionError'
import { ArticleStatusBadge } from '../components/ArticleStatusBadge'
import { DistrictBadge } from '../components/DistrictBadge'
import type { GuidanceDistrict } from '../components/districts'
import { formatSriLankaDay } from '../components/dates'
import { GuidanceArticleForm } from '../components/GuidanceArticleForm'
import { LanguageVersions } from '../components/LanguageVersions'
import { ReasonForm } from '../components/ReasonForm'
import { OfficerAdvice } from '../components/OfficerAdvice'
import { SafetyCheck } from '../components/SafetyCheck'
import { asksForSafetyCheck } from '../components/serverErrors'
import { stepsOf } from '../components/steps'
import { draftConflict, isSafetyArticle, type VersionConflict } from '../components/versionRules'
import {
  toCorrectRequest,
  toSaveRequest,
  type GuidanceArticleValues,
} from '../schemas/guidanceArticleSchemas'
import styles from '../components/AdminGuidance.module.css'

/** The ID in the address, or undefined when it is not a whole number from 1. */
function readId(value: string | undefined): number | undefined {
  return value !== undefined && /^\d{1,18}$/.test(value) && Number(value) >= 1
    ? Number(value)
    : undefined
}

/** What worked last, shown as a green message until the next step. */
type Done = 'saved' | 'submitted' | 'published' | 'sentBack' | 'corrected' | 'archived'

/**
 * Write a new guidance draft (ATC-042). After it is saved, the page of the new draft opens.
 */
export function AdminGuidanceNewPage() {
  const { t } = useTranslation('guidance')
  const navigate = useNavigate()
  const options = useGuidanceFormOptions()
  const create = useCreateGuidanceArticle()

  const save = async (values: GuidanceArticleValues) => {
    const article = await create.mutateAsync(toSaveRequest(values))
    await navigate(`../${article.id}`, { replace: true, relative: 'path' })
  }

  return (
    <div className={styles.page}>
      <Link to=".." relative="path" className={styles.back}>
        {t('admin.article.back')}
      </Link>
      <PageHeader title={t('admin.article.newTitle')} subtitle={t('admin.article.newIntro')} />
      <ActionError error={create.error} />
      <Card>
        <GuidanceArticleForm
          mode="create"
          crops={options.data?.crops ?? []}
          districts={options.data?.districts ?? []}
          officerTopics={options.data?.officerTopics ?? []}
          cropsUnavailable={!options.data}
          submitLabel={t('admin.action.saveDraft')}
          pending={create.isPending}
          onSave={save}
        />
      </Card>
    </div>
  )
}

/**
 * One guidance article for administrators (ATC-042), with the steps its status allows:
 * a draft is changed and sent for review; an article in review is checked, corrected if needed,
 * and published or sent back with what to fix; published guidance is corrected with a reason,
 * or archived. "Only authorised roles can publish" is checked by the server.
 */
export function AdminGuidanceArticlePage() {
  const { t } = useTranslation('guidance')
  const id = readId(useParams().id)
  const article = useAdminGuidanceArticle(id)

  const back = (
    <Link to=".." relative="path" className={styles.back}>
      {t('admin.article.back')}
    </Link>
  )

  if (id === undefined || (article.error instanceof ApiError && article.error.status === 404)) {
    return (
      <div className={styles.page}>
        {back}
        <Alert tone="warning" title={t('admin.article.notFoundTitle')}>
          {t('admin.article.notFoundText')}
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
    return (
      <div className={styles.page}>
        {back}
        <ActionError error={article.error} />
        <Button variant="secondary" onClick={() => void article.refetch()}>
          {t('state.retry')}
        </Button>
      </div>
    )
  }

  return (
    <div className={styles.page}>
      {back}
      <ArticleReview key={id} id={id} article={article.data} />
    </div>
  )
}

function ArticleReview({ id, article }: Readonly<{ id: number; article: AdminGuidanceArticle }>) {
  const { t } = useTranslation('guidance')
  const options = useGuidanceFormOptions()
  const update = useUpdateGuidanceArticle(id)
  const correct = useCorrectGuidanceArticle(id)
  const action = useGuidanceAction(id)
  const [done, setDone] = useState<Done>()
  const [error, setError] = useState<Error | null>(null)
  const [conflict, setConflict] = useState<VersionConflict>()

  /**
   * Runs one step: clears the last message, then shows what worked or why it failed.
   * "reason" is the language version that a refusal (409) would be about, if any.
   */
  const run = async (step: () => Promise<unknown>, success: Done, reason?: VersionConflict) => {
    setDone(undefined)
    setError(null)
    setConflict(reason)
    try {
      await step()
      setDone(success)
    } catch (failure) {
      setError(failure as Error)
      throw failure
    }
  }

  const step = (next: GuidanceAction, success: Done) => run(() => action.mutateAsync(next), success)

  const crops = options.data?.crops ?? []
  const districts = options.data?.districts ?? []
  const officerTopics = options.data?.officerTopics ?? []
  const pending = update.isPending || correct.isPending || action.isPending
  const status = article.status

  const saveDraft = (values: GuidanceArticleValues) => {
    const request = toSaveRequest(values)
    return run(() => update.mutateAsync(request), 'saved', draftConflict(article, request))
  }

  // A new saved version starts the forms again from the saved values
  const version = article.updatedAt

  return (
    <>
      <div lang={article.language?.toLowerCase()}>
        <PageHeader title={article.title ?? ''} />
      </div>
      <div className={styles.badges}>
        {status && <ArticleStatusBadge status={status} />}
        {article.language && <Badge>{t(`admin.language.${article.language}`)}</Badge>}
        {article.topic && <Badge>{t(`topic.${article.topic}`)}</Badge>}
      </div>
      <Dates article={article} />

      {done && (
        <Alert tone="success" title={t(`admin.done.${done}`)}>
          {t(`admin.done.${done}Text`)}
        </Alert>
      )}
      <ActionError error={error} conflict={conflict} />

      {status === 'DRAFT' && article.reviewNote && (
        <Alert tone="warning" title={t('admin.article.sentBackTitle')}>
          {article.reviewNote}
        </Alert>
      )}

      {status !== 'DRAFT' && (
        <Preview
          article={article}
          contactOfficer={isSafetyArticle(article, officerTopics)}
          districts={districts.filter(
            (district) => district.id !== undefined && article.districtIds?.includes(district.id),
          )}
        />
      )}

      {status === 'IN_REVIEW' && (
        <Card title={t('admin.review.title')}>
          <div className={styles.actions}>
            <p className={styles.intro}>{t('admin.review.publishNote')}</p>
            <PublishStep
              key={version}
              checkNeeded={article.safetyCheckNeeded ?? false}
              pending={pending}
              onPublish={(safetyWordingChecked) =>
                step({ action: 'publish', safetyWordingChecked }, 'published')
              }
            />
            <ReasonForm
              label={t('admin.review.sendBackLabel')}
              hint={t('admin.review.sendBackHint')}
              submitLabel={t('admin.action.sendBack')}
              pending={pending}
              onSubmit={(reason) => step({ action: 'send-back', reason }, 'sentBack')}
            />
          </div>
        </Card>
      )}

      {(status === 'DRAFT' || status === 'IN_REVIEW') && (
        <Card
          title={t(status === 'DRAFT' ? 'admin.article.editTitle' : 'admin.review.correctTitle')}
        >
          <GuidanceArticleForm
            key={version}
            mode="edit"
            article={article}
            crops={crops}
            districts={districts}
            officerTopics={officerTopics}
            cropsUnavailable={!options.data}
            submitLabel={t('admin.action.save')}
            pending={pending}
            onSave={saveDraft}
          />
        </Card>
      )}

      {status === 'DRAFT' && (
        <Card title={t('admin.article.submitTitle')}>
          <div className={styles.actions}>
            <p className={styles.intro}>
              {t(
                article.sourceName ? 'admin.article.submitNote' : 'admin.article.submitNeedsSource',
              )}
            </p>
            <Button
              withIcon
              disabled={pending || !article.sourceName}
              onClick={() => void step({ action: 'submit' }, 'submitted').catch(() => {})}
            >
              {t('admin.action.submit')}
            </Button>
          </div>
        </Card>
      )}

      {status === 'PUBLISHED' && (
        <>
          <Card title={t('admin.published.correctTitle')}>
            <p className={styles.intro}>{t('admin.published.correctNote')}</p>
            <GuidanceArticleForm
              key={version}
              mode="correct"
              article={article}
              crops={crops}
              districts={districts}
              officerTopics={officerTopics}
              cropsUnavailable={!options.data}
              submitLabel={t('admin.action.correct')}
              pending={pending}
              onSave={(values) =>
                run(() => correct.mutateAsync(toCorrectRequest(values)), 'corrected')
              }
            />
          </Card>
          <Card title={t('admin.published.archiveTitle')}>
            <p className={styles.intro}>{t('admin.published.archiveNote')}</p>
            <ReasonForm
              label={t('admin.published.archiveLabel')}
              submitLabel={t('admin.action.archive')}
              pending={pending}
              onSubmit={(reason) => step({ action: 'archive', reason }, 'archived')}
            />
          </Card>
        </>
      )}

      <LanguageVersions id={id} article={article} />

      {status === 'ARCHIVED' && (
        <Alert tone="warning" title={t('admin.article.archivedTitle')}>
          {t('admin.article.archivedText')}
        </Alert>
      )}
    </>
  )
}

/**
 * The publish button. A Sinhala safety article can be published only after the admin confirms
 * that its wording was checked (ATC-046); the tick starts again when the text is saved.
 */
function PublishStep({
  checkNeeded,
  pending,
  onPublish,
}: Readonly<{
  checkNeeded: boolean
  pending: boolean
  onPublish: (safetyWordingChecked: boolean) => Promise<unknown>
}>) {
  const { t } = useTranslation('guidance')
  const [checked, setChecked] = useState(false)
  // Another admin may have made it a safety article since this page was opened
  const [asked, setAsked] = useState(false)
  const needed = checkNeeded || asked

  const publish = async () => {
    try {
      await onPublish(needed && checked)
    } catch (error) {
      // The page shows why it failed (ActionError)
      setAsked((before) => before || asksForSafetyCheck(error))
    }
  }

  return (
    <>
      {needed && (
        <SafetyCheck checked={checked} onChange={(event) => setChecked(event.target.checked)} />
      )}
      <Button withIcon disabled={pending || (needed && !checked)} onClick={() => void publish()}>
        {t('admin.action.publish')}
      </Button>
    </>
  )
}

/** When it was saved, published and last approved. */
function Dates({ article }: Readonly<{ article: AdminGuidanceArticle }>) {
  const { t } = useTranslation('guidance')
  return (
    <p className={styles.meta}>
      {article.updatedAt && t('admin.list.changed', { date: formatSriLankaDay(article.updatedAt) })}
      {article.publishedAt &&
        ` · ${t('list.published', { date: formatSriLankaDay(article.publishedAt) })}`}
      {article.reviewedAt &&
        ` · ${t('admin.article.reviewed', { date: formatSriLankaDay(article.reviewedAt) })}`}
    </p>
  )
}

/** The steps and source as farmers will see them, to check before publishing. */
function Preview({
  article,
  contactOfficer,
  districts,
}: Readonly<{
  article: AdminGuidanceArticle
  /** Farmers are told to contact an officer (ATC-044) */
  contactOfficer: boolean
  districts: GuidanceDistrict[]
}>) {
  const { t } = useTranslation('guidance')
  return (
    <Card title={t('admin.article.previewTitle')}>
      <DistrictBadge districts={districts} showAll />
      {contactOfficer && <OfficerAdvice about="article" />}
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
