import type { TFunction } from 'i18next'
import { useTranslation } from 'react-i18next'
import { Alert, Button, CardSubheading } from '../../../components/ui'
import { formatArea } from '../../../lib/area'
import { formatUpdatedAt } from '../../../lib/format'
import { usePlotChanges, type FarmFormOptions, type PlotChange } from '../api/queries'
import { unitName } from './farmText'
import styles from './PlotHistory.module.css'

type PlotHistoryProps = {
  plotId: number
  plotName: string
  lists: FarmFormOptions | undefined
}

/** The changes of one save share a time, so they are shown together under it */
type Save = { changedAt: string; changes: PlotChange[] }

function bySave(changes: PlotChange[]): Save[] {
  const saves: Save[] = []
  for (const change of changes) {
    const last = saves.at(-1)
    if (last && last.changedAt === change.changedAt) {
      last.changes.push(change)
    } else {
      saves.push({ changedAt: change.changedAt ?? '', changes: [change] })
    }
  }
  return saves
}

/** The fields whose values are codes from a list, with the list's name in farms.json */
const LISTS = {
  SOIL_TYPE: 'soilType',
  IRRIGATION: 'irrigation',
  WATER_SOURCE: 'waterSource',
} as const

/**
 * The history of a plot (ATC-015): when it was added and each change, newest first. Only the
 * farmer sees it. The place is only said to be saved, moved or removed: the server never sends
 * where.
 */
export function PlotHistory({ plotId, plotName, lists }: Readonly<PlotHistoryProps>) {
  const { t, i18n } = useTranslation('farms')
  const history = usePlotChanges(plotId)
  const headingId = `plot-${plotId}-history`

  /** "2.5 ACRE" from the server, as "2.5 Acre" in the screen's language */
  const area = (value: string | null | undefined) => {
    if (!value) return t('history.notSet')
    const [number, unitCode] = value.split(' ')
    return t('plot.area', {
      value: formatArea(Number(number)),
      unit: unitName(lists, unitCode, i18n.language),
    })
  }

  return (
    <section className={styles.history} aria-labelledby={headingId}>
      <CardSubheading id={headingId} className={styles.title}>
        {t('history.title', { name: plotName })}
      </CardSubheading>
      {history.isPending && <p className={styles.note}>{t('history.loading')}</p>}
      {history.isError && (
        <Alert tone="error">
          {t('history.failed')}{' '}
          <Button variant="secondary" onClick={() => void history.refetch()}>
            {t('history.retry')}
          </Button>
        </Alert>
      )}
      {history.isSuccess &&
        (history.data.length === 0 ? (
          <p className={styles.note}>{t('history.empty')}</p>
        ) : (
          <ol className={styles.saves}>
            {bySave(history.data).map((save) => (
              <li key={save.changedAt} className={styles.save}>
                <time dateTime={save.changedAt} className={styles.when}>
                  {formatUpdatedAt(save.changedAt)}
                </time>
                <ul className={styles.changes}>
                  {save.changes.map((change, index) => (
                    <li key={`${change.field ?? change.kind}-${index}`}>
                      {describe(t, change, area)}
                    </li>
                  ))}
                </ul>
              </li>
            ))}
          </ol>
        ))}
      <p className={styles.note}>{t('history.private')}</p>
    </section>
  )
}

/** One line of the history, in words */
function describe(
  t: TFunction<'farms'>,
  change: PlotChange,
  area: (value: string | null | undefined) => string,
): string {
  if (change.kind === 'ADDED') return t('history.added')
  if (change.kind === 'REMOVED') return t('history.removed')
  const { field, oldValue, newValue } = change
  switch (field) {
    case 'NAME':
      return t('history.change', {
        field: t('history.fields.NAME'),
        from: oldValue ?? '',
        to: newValue ?? '',
      })
    case 'AREA':
      return t('history.change', {
        field: t('history.fields.AREA'),
        from: area(oldValue),
        to: area(newValue),
      })
    case 'AREA_METHOD':
      return t(newValue === 'LENGTH_WIDTH' ? 'history.methodLengthWidth' : 'history.methodEntered')
    case 'LOCATION':
      if (!oldValue) return t('history.placeSaved')
      return newValue ? t('history.placeMoved') : t('history.placeRemoved')
    case 'SOIL_TYPE':
    case 'IRRIGATION':
    case 'WATER_SOURCE': {
      const list = LISTS[field]
      const name = (code: string | null | undefined) =>
        code ? t(`${list}.${code}` as `soilType.SANDY`) : t('plotForm.notSure')
      return t('history.change', {
        field: t(`history.fields.${field}`),
        from: name(oldValue),
        to: name(newValue),
      })
    }
    default:
      return t('history.changed')
  }
}
