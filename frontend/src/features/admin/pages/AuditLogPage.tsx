import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { useSearchParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, Input, PageHeader, Pager, Select } from '../../../components/ui'
import {
  NO_FILTERS,
  useAuditFilterOptions,
  useAuditLog,
  type AuditFilters,
} from '../api/auditQueries'
import styles from '../components/AuditLog.module.css'
import { AuditEntryRow } from '../components/AuditEntryRow'
import { auditSearchSchema, type AuditErrorKey } from '../schemas/auditSchema'

const FILTER_NAMES = Object.keys(NO_FILTERS) as (keyof AuditFilters)[]

/** The search is kept in the page address, so a reload or a shared link shows the same changes */
function readFilters(params: URLSearchParams): AuditFilters {
  return Object.fromEntries(
    FILTER_NAMES.map((name) => [name, params.get(name) ?? '']),
  ) as AuditFilters
}

function readPage(params: URLSearchParams): number {
  const value = params.get('page')
  return value && /^[1-9]\d{0,5}$/.test(value) ? Number(value) - 1 : 0
}

/**
 * The audit history of every module (ATC-097): who changed what, when, why, before and after.
 * Only administrators can open it, and nobody can change it.
 */
export function AuditLogPage() {
  const { t } = useTranslation('admin')
  const [params, setParams] = useSearchParams()
  const filters = readFilters(params)
  const page = readPage(params)
  const log = useAuditLog(filters, page)
  const noAccess = log.error instanceof ApiError && [401, 403].includes(log.error.status)

  const show = (next: AuditFilters, nextPage: number) => {
    const nextParams = new URLSearchParams()
    FILTER_NAMES.forEach((name) => {
      const value = next[name].trim()
      if (value) nextParams.set(name, value)
    })
    if (nextPage > 0) nextParams.set('page', String(nextPage + 1))
    setParams(nextParams)
  }

  return (
    <div className={styles.page}>
      <PageHeader title={t('auditLog.title')} subtitle={t('auditLog.intro')} />
      {noAccess ? (
        <Alert tone="error" title={t('auditLog.noAccessTitle')}>
          {t('auditLog.noAccessText')}
        </Alert>
      ) : (
        <>
          {/* The form shows the search in the address again when it changes, for example with Back */}
          <SearchForm
            key={params.toString()}
            filters={filters}
            onSearch={(next) => show(next, 0)}
          />
          <Card title={t('auditLog.results')}>
            <Results
              filters={filters}
              page={page}
              onPage={(next) => {
                show(filters, next)
                window.scrollTo({ top: 0 })
              }}
            />
          </Card>
        </>
      )}
    </div>
  )
}

function SearchForm({
  filters,
  onSearch,
}: Readonly<{ filters: AuditFilters; onSearch: (filters: AuditFilters) => void }>) {
  const { t } = useTranslation('admin')
  const options = useAuditFilterOptions()
  const actionLabels = useActionLabels()
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<AuditFilters>({
    resolver: zodResolver(auditSearchSchema),
    defaultValues: filters,
  })
  const error = (key: string | undefined) => key && t(`auditLog.error.${key as AuditErrorKey}`)
  // A choice from the address that no row has (yet) still shows, so the form never lies
  const withCurrent = (list: string[] | undefined, current: string) =>
    current && !list?.includes(current) ? [current, ...(list ?? [])] : (list ?? [])

  return (
    <Card title={t('auditLog.searchTitle')}>
      <form
        className={styles.filters}
        noValidate
        onSubmit={(event) => void handleSubmit(onSearch)(event)}
      >
        <Select label={t('auditLog.action')} {...register('action')}>
          <option value="">{t('auditLog.any')}</option>
          {withCurrent(options.data?.actions, filters.action).map((action) => (
            <option key={action} value={action}>
              {actionLabels(action)}
            </option>
          ))}
        </Select>
        <Select label={t('auditLog.entity')} {...register('entity')}>
          <option value="">{t('auditLog.any')}</option>
          {withCurrent(options.data?.entities, filters.entity).map((entity) => (
            <option key={entity} value={entity}>
              {entity}
            </option>
          ))}
        </Select>
        <Input
          label={t('auditLog.entityId')}
          hint={t('auditLog.entityIdHint')}
          inputMode="numeric"
          error={error(errors.entityId?.message)}
          {...register('entityId')}
        />
        <Input
          label={t('auditLog.actorId')}
          hint={t('auditLog.actorIdHint')}
          inputMode="numeric"
          error={error(errors.actorId?.message)}
          {...register('actorId')}
        />
        <Input label={t('auditLog.from')} type="date" {...register('from')} />
        <Input
          label={t('auditLog.to')}
          type="date"
          error={error(errors.to?.message)}
          {...register('to')}
        />
        <div className={styles.buttons}>
          <Button type="submit">{t('auditLog.search')}</Button>
          <Button variant="secondary" onClick={() => onSearch(NO_FILTERS)}>
            {t('auditLog.clear')}
          </Button>
        </div>
      </form>
    </Card>
  )
}

function Results({
  filters,
  page,
  onPage,
}: Readonly<{ filters: AuditFilters; page: number; onPage: (page: number) => void }>) {
  const { t } = useTranslation('admin')
  const { data, isPending, isError, isPlaceholderData } = useAuditLog(filters, page)
  const actionLabels = useActionLabels()

  if (isPending) return <p role="status">{t('auditLog.loading')}</p>
  if (isError) return <Alert tone="error">{t('auditLog.loadError')}</Alert>
  const items = data.items ?? []
  const totalPages = data.totalPages ?? 0
  if (items.length === 0) return <p>{t('auditLog.empty')}</p>

  return (
    <>
      <p aria-live="polite">{t('auditLog.found', { count: data.totalItems ?? 0 })}</p>
      {isPlaceholderData && <p role="status">{t('auditLog.loading')}</p>}
      <ul className={styles.list} aria-label={t('auditLog.results')}>
        {items.map((entry) => (
          <li key={entry.id}>
            <AuditEntryRow entry={entry} actionLabel={actionLabels(entry.action ?? '')} />
          </li>
        ))}
      </ul>
      <Pager
        page={page}
        totalPages={totalPages}
        onChange={onPage}
        labels={{
          nav: t('auditLog.pages'),
          previous: t('dataStatus.pager.previous'),
          next: t('dataStatus.pager.next'),
          status: t('dataStatus.pager.status', { page: page + 1, total: totalPages }),
        }}
      />
    </>
  )
}

/** The name of an action in the user's language; a new action shows its code until it has one */
function useActionLabels() {
  const { t } = useTranslation('admin')
  const known = t('auditLog.actions', { returnObjects: true }) as Record<string, string>
  return (action: string) => known[action] ?? action
}
