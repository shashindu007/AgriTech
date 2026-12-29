import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Badge, Tile } from '../../../components/ui'
import { formatUpdatedAt } from '../../../lib/format'
import type { AuditLogEntry } from '../api/auditQueries'
import { isTradeKind, tradeAddress } from '../api/tradeQueries'
import styles from './AuditLog.module.css'

type Values = Record<string, unknown> | null | undefined

/** A saved value as text: numbers and words as they are, lists and groups as JSON */
function show(value: unknown): string {
  if (value === undefined || value === null) return '—'
  return typeof value === 'object' ? JSON.stringify(value) : String(value)
}

/** The fields of before and after, in the order they were saved */
function fields(before: Values, after: Values): string[] {
  return [...new Set([...Object.keys(before ?? {}), ...Object.keys(after ?? {})])]
}

/** One change of the audit history (ATC-097): who, when, what, why, before and after. */
export function AuditEntryRow({
  entry,
  actionLabel,
}: Readonly<{ entry: AuditLogEntry; actionLabel: string }>) {
  const { t } = useTranslation('admin')
  const names = fields(entry.before, entry.after)
  const who = entry.actorId
    ? t('auditLog.by', { name: entry.actorName ?? t('auditLog.removedUser'), id: entry.actorId })
    : t('auditLog.bySystem')

  return (
    <Tile className={styles.row}>
      <p className={styles.title}>
        <Badge>{actionLabel}</Badge>
        <span>{t('auditLog.record', { entity: entry.entity, id: entry.entityId })}</span>
      </p>
      <p className={styles.quiet}>
        {who} · {formatUpdatedAt(entry.createdAt ?? '')}
      </p>
      {entry.reason && (
        <p>
          <strong>{t('auditLog.reason')}</strong> {entry.reason}
        </p>
      )}
      {isTradeKind(entry.entity) && (
        <Link className={styles.link} to={tradeAddress(entry.entity, entry.entityId ?? 0)}>
          {t('auditLog.wholeHistory')}
        </Link>
      )}
      {names.length > 0 && (
        <details className={styles.values}>
          <summary>{t('auditLog.showValues')}</summary>
          <table>
            <thead>
              <tr>
                <th scope="col">{t('auditLog.field')}</th>
                <th scope="col">{t('auditLog.before')}</th>
                <th scope="col">{t('auditLog.after')}</th>
              </tr>
            </thead>
            {/* The server saves the field names and values as they are in the database */}
            <tbody lang="en">
              {names.map((name) => (
                <tr key={name}>
                  <th scope="row">{name}</th>
                  <td>{show(entry.before?.[name])}</td>
                  <td>{show(entry.after?.[name])}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </details>
      )}
    </Tile>
  )
}
