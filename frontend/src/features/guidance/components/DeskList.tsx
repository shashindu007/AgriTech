import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { Alert, Badge, Button, Card, Chip, EmptyState, Pager, Tile } from '../../../components/ui'
import { isNoAccess } from '../../../lib/queryProblems'
import {
  ARTICLE_STATUSES,
  useDeskList,
  type AdminGuidanceSummary,
  type ArticleStatus,
  type GuidanceDesk,
} from '../api/queries'
import { ActionError } from './ActionError'
import { ArticleStatusBadge } from './ArticleStatusBadge'
import { formatSriLankaDay } from './dates'
import styles from './AdminGuidance.module.css'

/** The status in the address (?status=IN_REVIEW), or undefined for all of them. */
function readStatus(value: string | null): ArticleStatus | undefined {
  return ARTICLE_STATUSES.find((status) => status === value)
}

function readPage(value: string | null): number {
  return value !== null && /^\d{1,6}$/.test(value) ? Number(value) : 0
}

type DeskListProps = {
  desk: GuidanceDesk
  /** What to do when there is no article at all */
  emptyText: string
  /** Shown above the list, unless the server refuses the list */
  children?: ReactNode
}

/** The articles somebody works on, in any status, with a filter by status and pages. */
export function DeskList({ desk, emptyText, children }: Readonly<DeskListProps>) {
  const { t } = useTranslation('guidance')
  const [params, setParams] = useSearchParams()
  const status = readStatus(params.get('status'))
  const page = readPage(params.get('page'))
  const list = useDeskList(desk, status, page)
  const items = list.data?.items ?? []
  const totalPages = list.data?.totalPages ?? 0

  const choose = (next: ArticleStatus | undefined) =>
    setParams(next ? { status: next } : {}, { replace: true })

  if (isNoAccess(list.error)) {
    return <ActionError error={list.error} desk={desk} />
  }

  return (
    <>
      {children}
      <div className={styles.chips} role="group" aria-label={t('admin.list.statusFilter')}>
        <Chip selected={!status} onClick={() => choose(undefined)}>
          {t('admin.list.all')}
        </Chip>
        {ARTICLE_STATUSES.map((value) => (
          <Chip key={value} selected={status === value} onClick={() => choose(value)}>
            {t(`admin.status.${value}`)}
          </Chip>
        ))}
      </div>

      {list.isPending && (
        <p role="status" className={styles.loading}>
          {t('state.loading')}
        </p>
      )}
      {list.isError && (
        <div className={styles.actions}>
          <Alert tone="error" title={t('state.errorTitle')}>
            {t('state.errorText')}
          </Alert>
          <Button variant="secondary" onClick={() => void list.refetch()}>
            {t('state.retry')}
          </Button>
        </div>
      )}

      {list.data && items.length === 0 && (
        <EmptyState
          title={status ? t('admin.list.noneInStatus') : t('admin.list.emptyTitle')}
          text={status ? undefined : emptyText}
        />
      )}

      {items.length > 0 && (
        <Card>
          <ul className={styles.list} aria-label={t('admin.list.label')}>
            {items.map((article) => (
              <li key={article.id}>
                <ArticleRow article={article} />
              </li>
            ))}
          </ul>
        </Card>
      )}

      {list.data && (
        <Pager
          page={page}
          totalPages={totalPages}
          onChange={(next) =>
            setParams(status ? { status, page: String(next) } : { page: String(next) })
          }
          labels={{
            nav: t('pager.label'),
            previous: t('pager.previous'),
            next: t('pager.next'),
            status: t('pager.status', { page: page + 1, total: totalPages }),
          }}
        />
      )}
    </>
  )
}

function ArticleRow({ article }: Readonly<{ article: AdminGuidanceSummary }>) {
  const { t } = useTranslation('guidance')
  return (
    <Tile className={styles.row}>
      <Link
        to={String(article.id)}
        className={styles.rowTitle}
        lang={article.language?.toLowerCase()}
      >
        {article.title}
      </Link>
      <div className={styles.badges}>
        {article.status && <ArticleStatusBadge status={article.status} />}
        {article.language && <Badge>{t(`admin.language.${article.language}`)}</Badge>}
        {article.topic && <Badge>{t(`topic.${article.topic}`)}</Badge>}
        {!article.sourceName && <Badge tone="alert">{t('admin.list.noSource')}</Badge>}
      </div>
      {article.reviewNote && article.status === 'DRAFT' && (
        <p className={styles.meta}>{t('admin.list.sentBack', { note: article.reviewNote })}</p>
      )}
      {article.updatedAt && (
        <p className={styles.meta}>
          {t('admin.list.changed', { date: formatSriLankaDay(article.updatedAt) })}
        </p>
      )}
    </Tile>
  )
}
