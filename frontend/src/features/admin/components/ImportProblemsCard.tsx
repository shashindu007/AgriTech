import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Badge, Card, Pager, Tile } from '../../../components/ui'
import { formatReportDate, formatUpdatedAt } from '../../../lib/format'
import { useImportProblems, type ImportProblem } from '../api/dataStatusQueries'
import styles from './DataStatus.module.css'
import { ListState } from './ListState'

/** The price imports that did not save every row, with the errors and how to fix them (ATC-094) */
export function ImportProblemsCard() {
  const { t } = useTranslation('admin')
  const [page, setPage] = useState(0)
  const { data, isPending, isError } = useImportProblems(page)
  const totalPages = data?.totalPages ?? 0
  return (
    <Card title={t('dataStatus.problems.title')}>
      <div className={styles.list}>
        <ListState
          query={{ data: data?.items, isPending, isError }}
          empty={<p>{t('dataStatus.problems.empty')}</p>}
        >
          {(problems) => (
            <>
              <p>{t('dataStatus.problems.tip')}</p>
              <Link to="/admin/prices" className={styles.link}>
                {t('dataStatus.problems.fix')}
              </Link>
              <ul className={styles.list}>
                {problems.map((problem) => (
                  <li key={problem.id}>
                    <ProblemRow problem={problem} />
                  </li>
                ))}
              </ul>
            </>
          )}
        </ListState>
        <Pager
          page={page}
          totalPages={totalPages}
          onChange={setPage}
          labels={{
            nav: t('dataStatus.pager.label'),
            previous: t('dataStatus.pager.previous'),
            next: t('dataStatus.pager.next'),
            status: t('dataStatus.pager.status', { page: page + 1, total: totalPages }),
          }}
        />
      </div>
    </Card>
  )
}

function ProblemRow({ problem }: Readonly<{ problem: ImportProblem }>) {
  const { t } = useTranslation('admin')
  const failed = problem.status === 'FAILED'
  const errors = problem.errors ?? []
  return (
    <Tile className={styles.row}>
      <p className={styles.title}>
        {t('dataStatus.problems.report', { date: formatReportDate(problem.reportDate ?? '') })}
        <Badge tone={failed ? 'error' : 'alert'}>
          {t(failed ? 'dataStatus.problems.FAILED' : 'dataStatus.problems.PARTIAL')}
        </Badge>
      </p>
      <p>
        {t('dataStatus.problems.counts', {
          saved: problem.rowsImported,
          rejected: problem.rowsRejected,
        })}
      </p>
      <p className={styles.quiet}>
        {[
          problem.sourceName,
          problem.method && t(`dataStatus.method.${problem.method}`),
          problem.finishedAt && formatUpdatedAt(problem.finishedAt),
        ]
          .filter(Boolean)
          .join(' · ')}
      </p>
      {errors.length > 0 && (
        <details className={styles.errors}>
          <summary>{t('dataStatus.problems.show')}</summary>
          <p className={styles.quiet}>{t('dataStatus.problems.english')}</p>
          {/* The server saves these lines in English */}
          <ul lang="en">
            {errors.map((line, index) => (
              <li key={`${index}-${line}`}>{line}</li>
            ))}
          </ul>
        </details>
      )}
    </Tile>
  )
}
