// Writes the result as a table that people can read, the slowest first.
import { MOST_FAILED, MOST_MS, USERS } from './targets.js'

const ms = (value) => (value === undefined ? '-' : `${Math.round(value)} ms`)

export function report({ metrics }, names) {
  const times = (name) => metrics[`http_req_duration{phase:pilot${name}}`]?.values ?? {}
  const row = (label, { count, med, 'p(95)': p95, max }) =>
    `| ${label} | ${count ?? 0} | ${ms(med)} | ${ms(p95)} | ${ms(max)} | ${p95 < MOST_MS ? 'yes' : '**no**'} |`

  const slowestFirst = names
    .map((name) => [name, times(`,name:${name}`)])
    .sort(([, a], [, b]) => (b['p(95)'] ?? 0) - (a['p(95)'] ?? 0))
  const failed = metrics['http_req_failed{phase:pilot}'].values.rate

  const text = [
    `### ${USERS} people at the same time`,
    '',
    `Target: 95% of the requests under ${MOST_MS} ms, and under ${MOST_FAILED * 100}% may fail.`,
    `Failed: ${(failed * 100).toFixed(2)}%`,
    '',
    '| Request | Count | Middle | 95% are faster than | Slowest | Fast enough |',
    '|---|---|---|---|---|---|',
    row('**All**', times('')),
    ...slowestFirst.map(([name, values]) => row(name, values)),
    '',
  ].join('\n')

  return { stdout: text, 'results/result.md': text }
}
