import { useTranslation } from 'react-i18next'
import { Badge, CardSubheading, ProgressBar } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { CycleCosts } from '../api/queries'
import styles from './CycleHarvest.module.css'
import resultStyles from './CycleResult.module.css'

type CycleHarvestProps = { cycle: CycleCosts }

/** Which text compares the two, so less than expected never depends on a colour or a minus sign */
function outcomeOf(difference: number): 'more' | 'less' | 'same' {
  if (difference === 0) return 'same'
  return difference > 0 ? 'more' : 'less'
}

/**
 * What the farmer expected to harvest next to what was harvested (ATC-029). The expected harvest
 * is their own estimate and is always labelled so. When the two cannot be compared, this says what
 * is missing instead of showing a number that looks like a bad harvest.
 */
export function CycleHarvest({ cycle }: Readonly<CycleHarvestProps>) {
  const { t, i18n } = useTranslation('finance')
  const harvest = cycle.harvest
  if (!harvest?.state) return null

  const growing = cycle.status === 'ACTIVE'
  const quantity = (value: number | null | undefined) =>
    `${formatQuantity(value ?? 0)} ${nameIn(harvest.unit, i18n.language)}`
  const difference = harvest.difference ?? 0
  const outcome = outcomeOf(difference)

  return (
    <div className={resultStyles.result}>
      <CardSubheading className={resultStyles.heading}>{t('harvest.title')}</CardSubheading>
      {harvest.expected != null && (
        <dl className={styles.numbers}>
          <div>
            <dt>
              {t('harvest.expected')} <Badge>{t('result.estimate')}</Badge>
            </dt>
            <dd>{quantity(harvest.expected)}</dd>
          </div>
          {harvest.state === 'COMPARED' && (
            <div>
              <dt>{t(growing ? 'harvest.harvestedSoFar' : 'harvest.harvested')}</dt>
              <dd>{quantity(harvest.harvested)}</dd>
            </div>
          )}
        </dl>
      )}
      {harvest.state === 'COMPARED' ? (
        <>
          <ProgressBar
            label={t('harvest.bar')}
            value={harvest.harvested ?? 0}
            max={harvest.expected ?? 0}
          />
          <p className={resultStyles.amount}>
            {t(`harvest.${growing && outcome === 'less' ? 'lessSoFar' : outcome}`, {
              amount: quantity(Math.abs(difference)),
            })}
          </p>
          {(harvest.lost ?? 0) > 0 && (
            <p className={resultStyles.note}>
              {t('harvest.lost', { amount: quantity(harvest.lost) })}
            </p>
          )}
        </>
      ) : (
        <p className={resultStyles.note}>
          {t(
            harvest.state === 'NO_HARVEST' && !growing
              ? 'harvest.missing.NO_HARVEST_FINISHED'
              : `harvest.missing.${harvest.state}`,
          )}
        </p>
      )}
    </div>
  )
}
