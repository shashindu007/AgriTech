import { useTranslation } from 'react-i18next'
import { Alert, Button, Card } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import { useCropCycles, useMyPlots, type CropCycle } from '../api/queries'
import { useSaveReminder } from '../api/reminderMutations'
import type { Reminder } from '../api/reminderQueries'
import { placeOf, type ReminderStart } from '../schemas/reminderSchemas'
import { ReminderForm } from './ReminderForm'
import { placeText, problemKey } from './reminderText'

type ReminderEditorProps = {
  /** The saved reminder to change; leave out for a new one */
  reminder?: Reminder
  /** What a new one starts with */
  start?: ReminderStart
  onDone: () => void
  /** After a save, when that is something else than closing the form */
  onSaved?: () => void
}

/** The reminder form in its card, connected to the server (ATC-036). */
export function ReminderEditor({
  reminder,
  start,
  onDone,
  onSaved = onDone,
}: Readonly<ReminderEditorProps>) {
  const { t, i18n } = useTranslation('reminders')
  const language = i18n.language
  const cycles = useCropCycles()
  const plots = useMyPlots()
  const save = useSaveReminder(reminder?.id)

  const cropChoice = (cycle: CropCycle) => ({
    value: `crop:${String(cycle.id)}`,
    name: [nameIn(cycle.crop, language), nameIn(cycle.variety, language), cycle.plotName]
      .filter(Boolean)
      .join(' · '),
  })

  const content = () => {
    if (cycles.data && plots.data) {
      const crops = cycles.data.filter((cycle) => cycle.status === 'ACTIVE').map(cropChoice)
      const fields = plots.data.map((plot) => ({
        value: `plot:${String(plot.id)}`,
        name: plot.name ?? '',
      }))
      // A saved reminder keeps its crop or plot, also when that is not in use any more
      const saved = reminder && placeOf(reminder)
      if (saved && [...crops, ...fields].every((choice) => choice.value !== saved)) {
        const list = saved.startsWith('crop') ? crops : fields
        list.push({ value: saved, name: placeText(reminder, language) || t('row.removedPlace') })
      }
      return (
        <ReminderForm
          crops={crops}
          plots={fields}
          reminder={reminder}
          start={start}
          onSave={(values) => save.mutate(values, { onSuccess: onSaved })}
          onCancel={onDone}
          pending={save.isPending}
          problem={save.isError ? t(`problem.${problemKey(save.error)}`) : undefined}
        />
      )
    }
    if (cycles.isError || plots.isError) {
      return (
        <>
          <Alert tone="error">{t('form.placesError')}</Alert>
          <Button
            variant="secondary"
            onClick={() => void Promise.all([cycles.refetch(), plots.refetch()])}
          >
            {t('page.retry')}
          </Button>
          <Button variant="secondary" onClick={onDone}>
            {t('form.cancel')}
          </Button>
        </>
      )
    }
    return <p role="status">{t('page.loading')}</p>
  }

  return <Card title={reminder ? t('form.editTitle') : t('form.newTitle')}>{content()}</Card>
}
