import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { useActiveDistricts } from '../../../components/form/masterDataQueries'
import { Alert, Button, Card, EmptyState, PageHeader, Pager } from '../../../components/ui'
import { useAddWarning } from '../api/mutations'
import { useAdminWarnings } from '../api/queries'
import { WarningForm } from '../components/WarningForm'
import { WarningRow } from '../components/WarningRow'
import { WarningSaveError } from '../components/WarningSaveError'
import styles from '../components/Warnings.module.css'
import { toNewWarning } from '../schemas/warningSchemas'

/**
 * Official warnings for administrators (ATC-035). The Department of Meteorology has no interface
 * for programs, so an administrator copies each warning here. The server checks the role on every
 * request.
 */
export function AdminWarningsPage() {
  const { t } = useTranslation('weather')
  const [page, setPage] = useState(0)
  const warnings = useAdminWarnings(page)
  const districts = useActiveDistricts()
  const add = useAddWarning()

  const header = <PageHeader title={t('admin.title')} subtitle={t('admin.intro')} />
  const { error } = warnings
  if (error instanceof ApiError && (error.status === 401 || error.status === 403)) {
    return (
      <div className={styles.page}>
        {header}
        <Alert tone="error" title={t('admin.errors.noAccessTitle')}>
          {t('admin.errors.noAccessText')}
        </Alert>
      </div>
    )
  }

  const failed = [warnings, districts].filter((query) => query.isError)
  const items = warnings.data?.items ?? []
  const totalPages = warnings.data?.totalPages ?? 0
  return (
    <div className={styles.page}>
      {header}
      {failed.length > 0 && (
        <div className={styles.failed}>
          <Alert tone="error" title={t('admin.errors.listTitle')}>
            {t('state.errorText')}
          </Alert>
          <Button
            variant="secondary"
            onClick={() => failed.forEach((query) => void query.refetch())}
          >
            {t('state.retry')}
          </Button>
        </div>
      )}
      {(warnings.isPending || districts.isPending) && (
        <p role="status" className={styles.quiet}>
          {t('warnings.loading')}
        </p>
      )}
      {districts.data && (
        <Card title={t('admin.addTitle')}>
          <div className={styles.form}>
            <WarningForm
              districts={districts.data}
              submitLabel={t('admin.add')}
              pending={add.isPending}
              onSave={async (values) => {
                await add.mutateAsync(toNewWarning(values))
                setPage(0)
              }}
            />
            {add.isSuccess && <Alert tone="success">{t('admin.added')}</Alert>}
            <WarningSaveError error={add.error} />
          </div>
        </Card>
      )}
      {warnings.data && items.length === 0 && (
        <EmptyState title={t('admin.emptyTitle')} text={t('admin.emptyText')} />
      )}
      {districts.data && items.length > 0 && (
        <Card title={t('admin.listTitle')}>
          <ul className={styles.list} aria-label={t('admin.listTitle')}>
            {items.map(
              ({ id, ...warning }) =>
                id !== undefined && (
                  <li key={id}>
                    <WarningRow warning={{ ...warning, id }} districts={districts.data} />
                  </li>
                ),
            )}
          </ul>
        </Card>
      )}
      <Pager
        page={page}
        totalPages={totalPages}
        onChange={setPage}
        labels={{
          nav: t('pager.label'),
          previous: t('pager.previous'),
          next: t('pager.next'),
          status: t('pager.status', { page: page + 1, total: totalPages }),
        }}
      />
    </div>
  )
}
