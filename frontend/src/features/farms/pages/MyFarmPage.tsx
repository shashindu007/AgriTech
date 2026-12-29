import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button, EmptyState, PageHeader } from '../../../components/ui'
import { isNoAccess } from '../../../lib/queryProblems'
import { useFarmFormOptions, useFarms, usePlots, type Farm } from '../api/queries'
import { AreaUnitSelect } from '../components/AreaUnitSelect'
import { FarmCard, type PlotEditing } from '../components/FarmCard'
import { FarmForm } from '../components/FarmForm'
import styles from './MyFarmPage.module.css'

/** Which form is open. Only one at a time, so the page never has two unsaved forms. */
type Editing =
  | { kind: 'newFarm' }
  | { kind: 'farm'; farmId: number }
  | { kind: 'plot'; farmId: number; plot: NonNullable<PlotEditing> }
  | undefined

/**
 * My farm (ATC-010): the signed-in farmer's farms and the plots on them. The server shows
 * each farmer only their own farms and checks this on every request.
 */
export function MyFarmPage() {
  const { t } = useTranslation('farms')
  const farms = useFarms()
  const plots = usePlots()
  const lists = useFarmFormOptions()
  const [editing, setEditing] = useState<Editing>()

  const failed = farms.error ?? plots.error
  // When only a reload fails, the farms and an open form stay: nobody loses what they typed
  const nothingToShow = failed !== null && (!farms.data || !plots.data)
  const noAccess = isNoAccess(farms.error) || isNoAccess(plots.error)
  const listsUnavailable = !lists.data
  const close = () => setEditing(undefined)

  const addFarm = (
    <Button withIcon onClick={() => setEditing({ kind: 'newFarm' })}>
      {t('page.addFarm')}
    </Button>
  )

  const content = () => {
    if (noAccess) {
      return (
        <Alert tone="error" title={t('state.noAccessTitle')}>
          {t('state.noAccessText')}
        </Alert>
      )
    }
    if (nothingToShow) {
      return (
        <Alert tone="error" title={t('state.loadErrorTitle')}>
          <p>{t('state.loadErrorText')}</p>
          <Button
            variant="secondary"
            onClick={() => void Promise.all([farms.refetch(), plots.refetch()])}
          >
            {t('state.retry')}
          </Button>
        </Alert>
      )
    }
    if (!farms.data || !plots.data) {
      return <p role="status">{t('page.loading')}</p>
    }
    const allPlots = plots.data
    const newFarmForm = editing?.kind === 'newFarm' && (
      <FarmForm lists={lists.data} listsUnavailable={listsUnavailable} onDone={close} />
    )
    // Keep the form in one place whether or not the list is empty. If it moved, React would
    // build it again after the first save and the "New farm" form would stay open.
    if (farms.data.length === 0 && !newFarmForm) {
      return <EmptyState title={t('empty.title')} text={t('empty.text')} action={addFarm} />
    }
    return (
      <div className={styles.farms}>
        {newFarmForm}
        {farms.data.map((farm: Farm) =>
          editing?.kind === 'farm' && editing.farmId === farm.id ? (
            <FarmForm
              key={farm.id}
              farm={farm}
              lists={lists.data}
              listsUnavailable={listsUnavailable}
              onDone={close}
            />
          ) : (
            <FarmCard
              key={farm.id}
              farm={farm}
              plots={allPlots.filter((plot) => plot.farmId === farm.id)}
              lists={lists.data}
              listsUnavailable={listsUnavailable}
              plotEditing={
                editing?.kind === 'plot' && editing.farmId === farm.id ? editing.plot : undefined
              }
              onEditFarm={() => setEditing({ kind: 'farm', farmId: farm.id ?? 0 })}
              onEditPlot={(plot) =>
                setEditing(plot ? { kind: 'plot', farmId: farm.id ?? 0, plot } : undefined)
              }
            />
          ),
        )}
      </div>
    )
  }

  const showAddButton = !noAccess && !nothingToShow && (farms.data?.length ?? 0) > 0
  return (
    <div className={styles.page}>
      <PageHeader
        title={t('page.title')}
        subtitle={t('page.intro')}
        actions={showAddButton && editing?.kind !== 'newFarm' ? addFarm : undefined}
      />
      {lists.isError && listsUnavailable && !noAccess && (
        <Alert tone="warning">{t('state.listsError')}</Alert>
      )}
      {(plots.data?.length ?? 0) > 0 && (
        <Link to="/farm/crops" className={styles.crops}>
          {t('page.openCrops')}
        </Link>
      )}
      {!noAccess && (
        <Link to="/farm/calendar" className={styles.crops}>
          {t('page.openCalendar')}
        </Link>
      )}
      {!noAccess && (
        <Link to="/farm/reminders" className={styles.crops}>
          {t('page.openReminders')}
        </Link>
      )}
      {(plots.data?.length ?? 0) > 0 && (
        <Link to="/farm/costs" className={styles.crops}>
          {t('page.openCosts')}
        </Link>
      )}
      {!noAccess && (
        <Link to="/farm/income" className={styles.crops}>
          {t('page.openIncome')}
        </Link>
      )}
      {(plots.data?.length ?? 0) > 0 && lists.data && (
        <div className={styles.areaUnit}>
          <AreaUnitSelect lists={lists.data} />
        </div>
      )}
      {!noAccess && !nothingToShow && <OldDataNotice queries={[farms, plots]} />}
      {content()}
    </div>
  )
}
