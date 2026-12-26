import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { ApiError } from '../../../api/client'
import {
  Alert,
  Badge,
  Button,
  Card,
  Chip,
  EmptyState,
  PageHeader,
  Pager,
  Tile,
} from '../../../components/ui'
import {
  ARTICLE_STATUSES,
  useAdminGuidanceList,
  type AdminGuidanceSummary,
  type ArticleStatus,
} from '../api/queries'
import { ArticleStatusBadge } from '../components/ArticleStatusBadge'
import { formatSriLankaDay } from '../components/dates'
import styles from '../components/AdminGuidance.module.css'

/** The status in the address (?status=IN_REVIEW), or undefined for all of them. */
function readStatus(value: string | null): ArticleStatus | undefined {
  return ARTICLE_STATUSES.find((status) => status === value)
}

function readPage(value: string | null): number {
  return value !== null && /^\d{1,6}$/.test(value) ? Number(value) : 0
}

/**
 * Guidance for administrators (ATC-042): every article in any status, newest change first.
 * "In review" is the review queue. Only administrators may open it; the server checks this on
 * every request.
 */
export function AdminGuidanceListPage() {
  const { t } = useTranslation('guidance')
  const navigate = useNavigate()
  const [params, setParams] = useSearchParams()
  const status = readStatus(params.get('status'))
  const page = readPage(params.get('page'))
  const list = useAdminGuidanceList(status, page)
  const items = list.data?.items ?? []
  const totalPages = list.data?.totalPages ?? 0

  const choose = (next: ArticleStatus | undefined) =>
    setParams(next ? { status: next } : {}, { replace: true })

  const header = (
    <PageHeader
      title={t('admin.list.title')}
      subtitle={t('admin.list.intro')}
      actions={
        <Button withIcon onClick={() => void navigate('new')}>
          {t('admin.list.new')}
        </Button>
      }
    />
  )

  if (list.error instanceof ApiError && (list.error.status === 401 || list.error.status === 403)) {
    return (
      <div className={styles.page}>
        {header}
        <Alert tone="error" title={t('admin.state.noAccessTitle')}>
          {t('admin.state.noAccessText')}
        </Alert>
      </div>
    )
  }

  return (
    <div className={styles.page}>
      {header}
      <Link to="/admin/announcements" className={styles.back}>
        {t('admin.list.announcements')}
      </Link>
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
          title={t(status ? 'admin.list.noneInStatus' : 'admin.list.emptyTitle')}
          text={status ? undefined : t('admin.list.emptyText')}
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
    </div>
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
