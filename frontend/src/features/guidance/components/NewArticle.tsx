import { useTranslation } from 'react-i18next'
import { Link, useNavigate } from 'react-router'
import { Card, PageHeader } from '../../../components/ui'
import { useCreateGuidanceArticle } from '../api/mutations'
import { useGuidanceFormOptions, type GuidanceDesk } from '../api/queries'
import { toSaveRequest, type GuidanceArticleValues } from '../schemas/guidanceArticleSchemas'
import { ActionError } from './ActionError'
import { GuidanceArticleForm } from './GuidanceArticleForm'
import styles from './AdminGuidance.module.css'

type NewArticleProps = {
  desk: GuidanceDesk
  /** The text of the link back to the list */
  back: string
  title: string
  intro: string
}

/** The form for a new draft. After it is saved, the page of the new draft opens. */
export function NewArticle({ desk, back, title, intro }: Readonly<NewArticleProps>) {
  const { t } = useTranslation('guidance')
  const navigate = useNavigate()
  const options = useGuidanceFormOptions(desk)
  const create = useCreateGuidanceArticle(desk)

  const save = async (values: GuidanceArticleValues) => {
    const article = await create.mutateAsync(toSaveRequest(values))
    await navigate(`../${article.id}`, { replace: true, relative: 'path' })
  }

  return (
    <div className={styles.page}>
      <Link to=".." relative="path" className={styles.back}>
        {back}
      </Link>
      <PageHeader title={title} subtitle={intro} />
      <ActionError error={create.error} desk={desk} />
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
