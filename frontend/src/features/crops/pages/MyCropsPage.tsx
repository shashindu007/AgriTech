import { useState, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, EmptyState, PageHeader } from '../../../components/ui'
import { useCropCycles, useMyPlots } from '../api/queries'
import { CropCycleCard } from '../components/CropCycleCard'
import { CropCycleEditor } from '../components/CropCycleEditor'
import styles from './MyCropsPage.module.css'

type MyCropsPageProps = {
  /** Shown above the crops. From the weather feature (ATC-034), so the router passes it in. */
  weatherAlerts?: ReactNode
}

/**
 * My crops (ATC-016): the crops on the signed-in farmer's plots. The server shows each farmer
 * only their own and checks this on every request.
 */
export function MyCropsPage({ weatherAlerts }: Readonly<MyCropsPageProps>) {
  const { t } = useTranslation('crops')
  const cycles = useCropCycles()
  const plots = useMyPlots()
  /** The open form: a new crop, or the cycle with this id. Only one at a time. */
  const [editing, setEditing] = useState<'new' | number>()
  const close = () => setEditing(undefined)

  const failed = cycles.error ?? plots.error
  // When only a reload fails, the crops and an open form stay: nobody loses what they typed
  const nothingToShow = failed !== null && (!cycles.data || !plots.data)
  const noAccess = failed instanceof ApiError && (failed.status === 401 || failed.status === 403)

  const planCrop = (
    <Button withIcon onClick={() => setEditing('new')}>
      {t('page.planCrop')}
    </Button>
  )

  const content = () => {
    if (noAccess) {
      return (
        <Alert tone="error" title={t('page.noAccessTitle')}>
          {t('page.noAccessText')}
        </Alert>
      )
    }
    if (nothingToShow) {
      return (
        <Alert tone="error" title={t('page.loadErrorTitle')}>
          <p>{t('page.loadErrorText')}</p>
          <Button
            variant="secondary"
            onClick={() => void Promise.all([cycles.refetch(), plots.refetch()])}
          >
            {t('page.retry')}
          </Button>
        </Alert>
      )
    }
    if (!cycles.data || !plots.data) {
      return <p role="status">{t('page.loading')}</p>
    }
    if (plots.data.length === 0) {
      return (
        <EmptyState
          title={t('page.noPlotsTitle')}
          text={t('page.noPlotsText')}
          action={<Link to="/farm">{t('page.openFarm')}</Link>}
        />
      )
    }
    if (cycles.data.length === 0 && editing !== 'new') {
      return (
        <EmptyState title={t('page.emptyTitle')} text={t('page.emptyText')} action={planCrop} />
      )
    }
    const choices = plots.data.map((plot) => ({ id: plot.id ?? 0, name: plot.name ?? '' }))
    return (
      <div className={styles.crops}>
        {editing === 'new' && <CropCycleEditor plots={choices} onDone={close} />}
        {cycles.data.map((cycle) =>
          editing === cycle.id ? (
            <CropCycleEditor key={cycle.id} plots={choices} cycle={cycle} onDone={close} />
          ) : (
            <CropCycleCard key={cycle.id} cycle={cycle} onEdit={() => setEditing(cycle.id)} />
          ),
        )}
      </div>
    )
  }

  const showPlanButton =
    !noAccess && !nothingToShow && (cycles.data?.length ?? 0) > 0 && editing !== 'new'
  return (
    <div className={styles.page}>
      <Link to="/farm" className={styles.back}>
        {t('page.back')}
      </Link>
      <PageHeader
        title={t('page.title')}
        subtitle={t('page.intro')}
        actions={showPlanButton ? planCrop : undefined}
      />
      {!noAccess && (
        <Link to="/farm/calendar" className={styles.back}>
          {t('page.openCalendar')}
        </Link>
      )}
      {!noAccess && (
        <Link to="/farm/reminders" className={styles.back}>
          {t('page.openReminders')}
        </Link>
      )}
      {!noAccess && (cycles.data?.length ?? 0) > 0 && weatherAlerts}
      {content()}
    </div>
  )
}
