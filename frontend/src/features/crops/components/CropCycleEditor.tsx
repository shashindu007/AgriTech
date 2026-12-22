import { useTranslation } from 'react-i18next'
import { useActiveUnits } from '../../../components/form'
import { Alert, Button, Card } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import { useSaveCropCycle } from '../api/mutations'
import { useVarieties, type CropCycle } from '../api/queries'
import { planProblemKey } from './cropProblem'
import { CropCycleForm, type PlotChoice } from './CropCycleForm'
import styles from './CropRecordForms.module.css'

type CropCycleEditorProps = {
  plots: readonly PlotChoice[]
  /** The saved cycle to change; leave out to plan a new crop */
  cycle?: CropCycle
  onDone: () => void
}

/** The crop form in its card, connected to the server (ATC-016). */
export function CropCycleEditor({ plots, cycle, onDone }: Readonly<CropCycleEditorProps>) {
  const { t, i18n } = useTranslation('crops')
  const save = useSaveCropCycle(cycle?.id)
  const units = useActiveUnits()
  const varieties = useVarieties(cycle?.cropId)
  // A drop-down shows its saved choice only if the choices are there when the form opens
  const loading = cycle !== undefined && (units.isPending || varieties.isPending)
  // Without its choices the form is not opened: its drop-downs would ask for them again, which
  // closes and opens the form without end
  const missing = [units, varieties].filter((list) => list.isError && !list.data)
  const failed = cycle !== undefined && missing.length > 0

  const content = () => {
    if (failed) {
      return (
        <div className={styles.form}>
          <Alert tone="error">{t('cycle.listsError')}</Alert>
          <div className={styles.buttons}>
            <Button
              variant="secondary"
              onClick={() => missing.forEach((list) => void list.refetch())}
            >
              {t('page.retry')}
            </Button>
            <Button variant="secondary" onClick={onDone}>
              {t('cycle.cancel')}
            </Button>
          </div>
        </div>
      )
    }
    if (loading) return <p role="status">{t('page.loading')}</p>
    return (
      <CropCycleForm
        plots={plots}
        cycle={cycle}
        onSave={(values) => save.mutate(values, { onSuccess: onDone })}
        onCancel={onDone}
        pending={save.isPending}
        problem={save.isError ? t(`problem.${planProblemKey(save.error)}`) : undefined}
      />
    )
  }

  return (
    <Card
      title={
        cycle
          ? t('cycle.editTitle', { crop: nameIn(cycle.crop, i18n.language) })
          : t('cycle.formTitle')
      }
    >
      {content()}
    </Card>
  )
}
