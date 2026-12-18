import { useTranslation } from 'react-i18next'
import { Alert, Table, type TableColumn } from '../../../components/ui'
import type { PriceImportResult, PriceRowError } from '../api/mutations'
import styles from './AdminPriceForm.module.css'

/** The columns of a price file, as the server names them in an error. */
const FILE_COLUMNS = [
  'crop',
  'variety',
  'market',
  'price_type',
  'unit',
  'price_min',
  'price_max',
  'price_avg',
] as const

type FileColumn = (typeof FILE_COLUMNS)[number]

function isFileColumn(column: string | null | undefined): column is FileColumn {
  return FILE_COLUMNS.includes(column as FileColumn)
}

/**
 * What happened to an uploaded price file (ATC-051): how many prices were saved, and each
 * line with a problem. The problem is shown from its code in the admin's language, so no
 * English text from the server is shown as if it were translated.
 */
export function ImportResult({ result }: Readonly<{ result: PriceImportResult }>) {
  const { t } = useTranslation('prices')
  const errors = result.errors ?? []
  const tone = { SUCCEEDED: 'success', PARTIAL: 'warning', FAILED: 'error' } as const
  const status =
    result.status === 'SUCCEEDED' || result.status === 'PARTIAL' ? result.status : 'FAILED'
  const title = {
    SUCCEEDED: t('admin.result.succeededTitle'),
    PARTIAL: t('admin.result.partialTitle'),
    FAILED: t('admin.result.failedTitle'),
  }[status]

  const columns: TableColumn<PriceRowError>[] = [
    { header: t('admin.result.line'), cell: (error) => error.line, align: 'end' },
    {
      header: t('admin.result.column'),
      cell: (error) =>
        isFileColumn(error.column)
          ? t(`admin.column.${error.column}`)
          : t('admin.result.wholeLine'),
    },
    {
      header: t('admin.result.problem'),
      cell: (error) => (error.problem ? t(`admin.problem.${error.problem}`) : error.message),
    },
  ]

  return (
    <div className={styles.result} aria-live="polite">
      <Alert tone={tone[status]} title={title}>
        <p>
          {t('admin.result.counts', {
            imported: result.rowsImported ?? 0,
            rejected: result.rowsRejected ?? 0,
          })}
        </p>
        {errors.length > 0 && <p>{t('admin.result.fixAndUpload')}</p>}
      </Alert>
      {errors.length > 0 && (
        // The title is shown here, not as the table caption: on a phone the table becomes a
        // list of tiles and the caption would be squeezed (components/ui/Table)
        <p className={styles.tableTitle} aria-hidden="true">
          {t('admin.result.tableCaption')}
        </p>
      )}
      {errors.length > 0 && (
        <Table
          caption={t('admin.result.tableCaption')}
          columns={columns}
          rows={errors}
          // A line can have more than one problem, so the line alone is not unique
          rowKey={(error) => `${error.line}-${error.column ?? ''}-${error.problem ?? ''}`}
        />
      )}
      {(result.errorsNotShown ?? 0) > 0 && (
        <p>{t('admin.result.notShown', { count: result.errorsNotShown })}</p>
      )}
    </div>
  )
}
