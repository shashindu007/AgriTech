import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button, CardSubheading, Select, Tile } from '../../../components/ui'
import { formatUpdatedAt } from '../../../lib/format'
import { useChangeStage } from '../api/mutations'
import { useStageChanges, type CropCycle } from '../api/queries'
import type { CropErrorKey } from '../schemas/amounts'
import {
  STAGES,
  stageChangeSchema,
  type StageChangeInput,
  type StageChangeValues,
} from '../schemas/cropCycleSchemas'
import { problemKey } from './cropProblem'
import styles from './StagePanel.module.css'

type StagePanelProps = { cycle: CropCycle; onClose: () => void }

/**
 * The stages a crop went through with their dates, and a form to move an active crop to
 * another stage (ATC-017). An earlier stage is allowed, so a wrong choice can be corrected.
 * Only "completed" cannot be undone, so the form warns about it first.
 */
export function StagePanel({ cycle, onClose }: Readonly<StagePanelProps>) {
  const { t } = useTranslation('crops')
  const id = cycle.id ?? 0
  const history = useStageChanges(id)
  const change = useChangeStage(id)
  const {
    control,
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<StageChangeInput, unknown, StageChangeValues>({
    resolver: zodResolver(stageChangeSchema),
    defaultValues: { stage: '' },
  })
  const chosen = useWatch({ control, name: 'stage' })
  const message = errors.stage?.message

  const onSubmit = handleSubmit(({ stage }) => change.mutate({ stage }, { onSuccess: onClose }))

  // 409: changed on another phone a moment ago. The lists load again, so the card is right.
  const conflict = change.error instanceof ApiError && change.error.status === 409

  return (
    <Tile className={styles.panel}>
      <CardSubheading className={styles.title}>{t('stage.history')}</CardSubheading>
      {history.isPending && <p role="status">{t('stage.loading')}</p>}
      {history.isError && <Alert tone="error">{t('stage.loadError')}</Alert>}
      {history.data && (
        <ol className={styles.history}>
          {history.data.map((entry) => (
            <li key={`${entry.stage}-${entry.changedAt}`}>
              <span className={styles.stage}>{t(`stage.${entry.stage ?? 'LAND_PREP'}`)}</span>
              <span className={styles.date}>{formatUpdatedAt(entry.changedAt ?? '')}</span>
            </li>
          ))}
        </ol>
      )}
      {cycle.status === 'ACTIVE' ? (
        <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
          <Select
            label={t('stage.new')}
            error={message ? t(`errors.${message as CropErrorKey}`) : undefined}
            {...register('stage')}
          >
            <option value="">{t('select.choose', { ns: 'common' })}</option>
            {STAGES.filter((stage) => stage !== cycle.currentStage).map((stage) => (
              <option key={stage} value={stage}>
                {t(`stage.${stage}`)}
              </option>
            ))}
          </Select>
          {chosen === 'COMPLETED' && <Alert tone="warning">{t('stage.completeWarning')}</Alert>}
          {change.isError && (
            <Alert tone="error">
              {conflict ? t('stage.conflict') : t(`problem.${problemKey(change.error)}`)}
            </Alert>
          )}
          <div className={styles.buttons}>
            <Button type="submit" disabled={change.isPending}>
              {change.isPending ? t('cycle.saving') : t('stage.save')}
            </Button>
            <Button variant="secondary" onClick={onClose} disabled={change.isPending}>
              {t('cycle.cancel')}
            </Button>
          </div>
        </form>
      ) : (
        <Button variant="secondary" className={styles.close} onClick={onClose}>
          {t('stage.close')}
        </Button>
      )}
    </Tile>
  )
}
