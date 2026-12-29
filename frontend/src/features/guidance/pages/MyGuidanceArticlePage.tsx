import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert, Card } from '../../../components/ui'
import { useSubmitGuidanceArticle, useUpdateGuidanceArticle } from '../api/mutations'
import { useGuidanceFormOptions, type AdminGuidanceArticle } from '../api/queries'
import { ActionError } from '../components/ActionError'
import { ArticleHead } from '../components/ArticleHead'
import { ArticleLoader } from '../components/ArticleLoader'
import { ArticlePreview } from '../components/ArticlePreview'
import { GuidanceArticleForm } from '../components/GuidanceArticleForm'
import { NewArticle } from '../components/NewArticle'
import { StepDone } from '../components/StepDone'
import { SubmitCard } from '../components/SubmitCard'
import { useArticleSteps } from '../hooks/useArticleSteps'
import { toSaveRequest } from '../schemas/guidanceArticleSchemas'

/** Write new local advice, saved as a draft (ATC-041). */
export function MyGuidanceNewPage() {
  const { t } = useTranslation('guidance')
  return (
    <NewArticle
      desk="mine"
      back={t('mine.back')}
      title={t('mine.newTitle')}
      intro={t('mine.newIntro')}
    />
  )
}

/**
 * One advice for the officer who wrote it (ATC-041). A draft is changed and sent for review;
 * after that it is only read here, because an administrator decides about it.
 */
export function MyGuidanceArticlePage() {
  const { t } = useTranslation('guidance')
  return (
    <ArticleLoader desk="mine" back={t('mine.back')}>
      {(id, article) => <MyArticle id={id} article={article} />}
    </ArticleLoader>
  )
}

/** Advice that is not a draft: what happens with it now, and how farmers see it. */
function ReadOnlyArticle({ article }: Readonly<{ article: AdminGuidanceArticle }>) {
  const { t } = useTranslation('guidance')
  const options = useGuidanceFormOptions('mine')
  return (
    <>
      {article.status && article.status !== 'DRAFT' && <p>{t(`mine.status.${article.status}`)}</p>}
      <ArticlePreview article={article} options={options.data} />
    </>
  )
}

function MyArticle({ id, article }: Readonly<{ id: number; article: AdminGuidanceArticle }>) {
  const { t } = useTranslation('guidance')
  const options = useGuidanceFormOptions('mine')
  const update = useUpdateGuidanceArticle('mine', id)
  const submit = useSubmitGuidanceArticle('mine', id)
  const { run, done, error } = useArticleSteps()
  const [unsaved, setUnsaved] = useState(false)
  const pending = update.isPending || submit.isPending

  return (
    <>
      <ArticleHead article={article} />
      <StepDone done={done} />
      <ActionError error={error} desk="mine" />

      {article.status === 'DRAFT' ? (
        <>
          {article.reviewNote && (
            <Alert tone="warning" title={t('admin.article.sentBackTitle')}>
              {article.reviewNote}
            </Alert>
          )}
          <Card title={t('admin.article.editTitle')}>
            <GuidanceArticleForm
              // A new saved version starts the form again from the saved values
              key={article.updatedAt}
              mode="edit"
              onUnsavedChange={setUnsaved}
              article={article}
              crops={options.data?.crops ?? []}
              districts={options.data?.districts ?? []}
              officerTopics={options.data?.officerTopics ?? []}
              cropsUnavailable={!options.data}
              submitLabel={t('admin.action.save')}
              pending={pending}
              onSave={(values) => run(() => update.mutateAsync(toSaveRequest(values)), 'saved')}
            />
          </Card>
          <SubmitCard
            article={article}
            pending={pending}
            unsaved={unsaved}
            onSubmit={() => run(() => submit.mutateAsync(), 'submitted')}
          />
        </>
      ) : (
        <ReadOnlyArticle article={article} />
      )}
    </>
  )
}
