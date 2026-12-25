import { useTranslation } from 'react-i18next'
import { Badge, Card, Tile } from '../../../components/ui'
import { formatReportDate, formatUpdatedAt } from '../../../lib/format'
import { isReportOld } from '../../../lib/priceAge'
import { useLatestPriceImports, type LatestPriceImport } from '../api/dataStatusQueries'
import styles from './DataStatus.module.css'
import { ListState } from './ListState'

/** The newest report of each price source (ATC-094). "Old" is the same limit that farmers see. */
export function PriceStatusCard() {
  const { t } = useTranslation('admin')
  const latest = useLatestPriceImports()
  return (
    <Card title={t('dataStatus.prices.title')}>
      <ListState query={latest} empty={<p>{t('dataStatus.prices.noData')}</p>}>
        {(sources) => (
          <ul className={styles.list}>
            {sources.map((source) => (
              <li key={source.sourceCode}>
                <SourceRow source={source} />
              </li>
            ))}
          </ul>
        )}
      </ListState>
    </Card>
  )
}

function SourceRow({ source }: Readonly<{ source: LatestPriceImport }>) {
  const { t } = useTranslation('admin')
  const { reportDate, savedAt } = source
  const old = !!reportDate && isReportOld(reportDate, source.updateFrequency)
  return (
    <Tile className={styles.row}>
      <p className={styles.title}>
        {source.sourceName}
        {!reportDate && <Badge>{t('dataStatus.prices.noData')}</Badge>}
        {reportDate && (
          <Badge tone={old ? 'alert' : 'green'}>
            {t(old ? 'dataStatus.prices.old' : 'dataStatus.upToDate')}
          </Badge>
        )}
      </p>
      {reportDate && (
        <p>
          {t('dataStatus.prices.report', {
            date: formatReportDate(reportDate),
            saved: source.pricesSaved,
          })}
        </p>
      )}
      {savedAt && (
        <p className={styles.quiet}>
          {t('dataStatus.prices.savedAt')}{' '}
          <time dateTime={savedAt}>{formatUpdatedAt(savedAt)}</time>
        </p>
      )}
    </Tile>
  )
}
