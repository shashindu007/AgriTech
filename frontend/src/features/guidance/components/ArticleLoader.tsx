import { Fragment, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button } from '../../../components/ui'
import { isNoAccess } from '../../../lib/queryProblems'
import { useDeskArticle, type AdminGuidanceArticle, type GuidanceDesk } from '../api/queries'
import { ActionError } from './ActionError'
import styles from './AdminGuidance.module.css'

/** The ID in the address, or undefined when it is not a whole number from 1. */
function readId(value: string | undefined): number | undefined {
  return value !== undefined && /^\d{1,18}$/.test(value) && Number(value) >= 1
    ? Number(value)
    : undefined
}

type ArticleLoaderProps = {
  desk: GuidanceDesk
  /** The text of the link back to the list */
  back: string
  children: (id: number, article: AdminGuidanceArticle) => ReactNode
}

/** Loads the article in the address, and says so when it is not there or could not be loaded. */
export function ArticleLoader({ desk, back, children }: Readonly<ArticleLoaderProps>) {
  const id = readId(useParams().id)
  return (
    <div className={styles.page}>
      <Link to=".." relative="path" className={styles.back}>
        {back}
      </Link>
      {id === undefined ? <NotFound /> : <Loaded desk={desk} id={id} render={children} />}
    </div>
  )
}

type LoadedProps = { desk: GuidanceDesk; id: number; render: ArticleLoaderProps['children'] }

function Loaded({ desk, id, render }: Readonly<LoadedProps>) {
  const { t } = useTranslation('guidance')
  const article = useDeskArticle(desk, id)

  if (article.isPending) {
    return (
      <p role="status" className={styles.loading}>
        {t('state.loading')}
      </p>
    )
  }
  if (article.error instanceof ApiError && article.error.status === 404) {
    return <NotFound />
  }
  if (!article.data || isNoAccess(article.error)) {
    return (
      <>
        <ActionError error={article.error} desk={desk} />
        <Button variant="secondary" onClick={() => void article.refetch()}>
          {t('state.retry')}
        </Button>
      </>
    )
  }
  // A failed reload keeps the page, so nobody loses the text they are writing (ATC-103). A new key
  // for another article, so no message or half-written text stays from the last one
  return (
    <Fragment key={id}>
      <OldDataNotice queries={[article]} />
      {render(id, article.data)}
    </Fragment>
  )
}

function NotFound() {
  const { t } = useTranslation('guidance')
  return (
    <Alert tone="warning" title={t('admin.article.notFoundTitle')}>
      {t('admin.article.notFoundText')}
    </Alert>
  )
}
