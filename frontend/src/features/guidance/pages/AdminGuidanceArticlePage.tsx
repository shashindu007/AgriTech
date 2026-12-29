import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert, Button, Card } from '../../../components/ui'
import {
  useCorrectGuidanceArticle,
  useGuidanceAction,
  useSubmitGuidanceArticle,
  useUpdateGuidanceArticle,
  type GuidanceAction,
} from '../api/mutations'
import { useGuidanceFormOptions, type AdminGuidanceArticle } from '../api/queries'
import { ActionError } from '../components/ActionError'
import { ArticleHead } from '../components/ArticleHead'
import { ArticleLoader } from '../components/ArticleLoader'
import { ArticlePreview } from '../components/ArticlePreview'
import { GuidanceArticleForm } from '../components/GuidanceArticleForm'
import { LanguageVersions } from '../components/LanguageVersions'
import { NewArticle } from '../components/NewArticle'
import { ReasonForm } from '../components/ReasonForm'
import { SafetyCheck } from '../components/SafetyCheck'
import { asksForSafetyCheck } from '../components/serverErrors'
import { StepDone } from '../components/StepDone'
import { SubmitCard } from '../components/SubmitCard'
import { draftConflict } from '../components/versionRules'
import { useArticleSteps, type ArticleStep } from '../hooks/useArticleSteps'
import {
  toCorrectRequest,
  toSaveRequest,
  type GuidanceArticleValues,
} from '../schemas/guidanceArticleSchemas'
import styles from '../components/AdminGuidance.module.css'

/** Write a new guidance draft (ATC-042). */
export function AdminGuidanceNewPage() {
  const { t } = useTranslation('guidance')
  return (
    <NewArticle
      desk="admin"
      back={t('admin.article.back')}
      title={t('admin.article.newTitle')}
      intro={t('admin.article.newIntro')}
    />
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
  return (
    <ArticleLoader desk="admin" back={t('admin.article.back')}>
      {(id, article) => <ArticleReview id={id} article={article} />}
    </ArticleLoader>
  )
}

function ArticleReview({ id, article }: Readonly<{ id: number; article: AdminGuidanceArticle }>) {
  const { t } = useTranslation('guidance')
  const options = useGuidanceFormOptions('admin')
  const update = useUpdateGuidanceArticle('admin', id)
  const correct = useCorrectGuidanceArticle(id)
  const action = useGuidanceAction(id)
  const submit = useSubmitGuidanceArticle('admin', id)
  const { run, done, error, conflict } = useArticleSteps()
  const [unsaved, setUnsaved] = useState(false)

  const step = (next: GuidanceAction, success: ArticleStep) =>
    run(() => action.mutateAsync(next), success)

  const crops = options.data?.crops ?? []
  const districts = options.data?.districts ?? []
  const officerTopics = options.data?.officerTopics ?? []
  const pending = update.isPending || correct.isPending || action.isPending || submit.isPending
  const status = article.status

  const saveDraft = (values: GuidanceArticleValues) => {
    const request = toSaveRequest(values)
    return run(() => update.mutateAsync(request), 'saved', draftConflict(article, request))
  }

  // A new saved version starts the forms again from the saved values
  const version = article.updatedAt

  return (
    <>
      <ArticleHead article={article} />
      <StepDone done={done} />
      <ActionError error={error} conflict={conflict} />

      {status === 'DRAFT' && article.reviewNote && (
        <Alert tone="warning" title={t('admin.article.sentBackTitle')}>
          {article.reviewNote}
        </Alert>
      )}

      {status !== 'DRAFT' && <ArticlePreview article={article} options={options.data} />}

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
            onUnsavedChange={setUnsaved}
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
        <SubmitCard
          article={article}
          pending={pending}
          unsaved={unsaved}
          onSubmit={() => run(() => submit.mutateAsync(), 'submitted')}
        />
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
