import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { useActiveUnits } from '../../../components/form'
import { Card } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import { useSaveCropCycle } from '../api/mutations'
import { useVarieties, type CropCycle } from '../api/queries'
import { CropCycleForm, type PlotChoice } from './CropCycleForm'

type CropCycleEditorProps = {
  plots: readonly PlotChoice[]
  /** The saved cycle to change; leave out to plan a new crop */
  cycle?: CropCycle
  onDone: () => void
}

/** What a failed save means for the farmer. */
function problemKey(error: unknown): 'checkFields' | 'finished' | 'notFound' | 'saveFailed' {
  if (error instanceof ApiError) {
    if (error.status === 400) return 'checkFields'
    if (error.status === 404) return 'notFound'
    if (error.status === 409) return 'finished'
  }
  return 'saveFailed'
}

/** The crop form in its card, connected to the server (ATC-016). */
export function CropCycleEditor({ plots, cycle, onDone }: Readonly<CropCycleEditorProps>) {
  const { t, i18n } = useTranslation('crops')
  const save = useSaveCropCycle(cycle?.id)
  const units = useActiveUnits()
  const varieties = useVarieties(cycle?.cropId)
  // A drop-down shows its saved choice only if the choices are there when the form opens
  const loading = cycle !== undefined && (units.isPending || varieties.isPending)

  return (
    <Card
      title={
        cycle
          ? t('cycle.editTitle', { crop: nameIn(cycle.crop, i18n.language) })
          : t('cycle.formTitle')
      }
    >
      {loading ? (
        <p role="status">{t('page.loading')}</p>
      ) : (
        <CropCycleForm
          plots={plots}
          cycle={cycle}
          onSave={(values) => save.mutate(values, { onSuccess: onDone })}
          onCancel={onDone}
          pending={save.isPending}
          problem={save.isError ? t(`problem.${problemKey(save.error)}`) : undefined}
        />
      )}
    </Card>
  )
}
