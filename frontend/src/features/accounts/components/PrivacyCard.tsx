import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Alert, Button, Card, CardSubheading } from '../../../components/ui'
import { useSessionStore, hasAnyRole } from '../../../stores/session'
import { usePrivacy, useSavePrivacy, type PrivacyChoices } from '../api/privacy'
import formStyles from './AccountForm.module.css'
import styles from '../pages/AccountPages.module.css'

type Choice = keyof PrivacyChoices

/**
 * Privacy controls (ATC-006): what the people the user trades with may see, such as the other side
 * of an order. Everything is private until the user chooses it. The preview comes from the server,
 * made by the same rule that other parts of the app use.
 */
export function PrivacyCard() {
  const { t } = useTranslation('accounts')
  const user = useSessionStore((state) => state.user)
  const privacy = usePrivacy()
  const save = useSavePrivacy()
  const saved = privacy.data
  const { register, handleSubmit, formState } = useForm<Required<PrivacyChoices>>({
    values: {
      shareName: saved?.shareName ?? false,
      sharePhone: saved?.sharePhone ?? false,
      shareEmail: saved?.shareEmail ?? false,
      shareVillage: saved?.shareVillage ?? false,
    },
  })

  if (privacy.isPending) {
    return <p role="status">{t('privacy.loading')}</p>
  }
  if (privacy.isError) {
    return (
      <Card title={t('privacy.title')} className={styles.card}>
        <Alert tone="error">{t('errors.privacyNotLoaded')}</Alert>
        <div>
          <Button variant="secondary" onClick={() => void privacy.refetch()}>
            {t('buyer.tryAgain')}
          </Button>
        </div>
      </Card>
    )
  }

  const choices: Choice[] = ['shareName', 'sharePhone', 'shareEmail']
  // Only a farmer profile has a village (ATC-004)
  if (hasAnyRole(user, ['FARMER'])) choices.push('shareVillage')
  const preview = saved?.preview
  const shown = [
    ['name', preview?.name],
    ['phone', preview?.phone],
    ['email', preview?.email],
    ...(hasAnyRole(user, ['FARMER']) ? [['village', preview?.village] as const] : []),
  ] as const

  const onSubmit = handleSubmit((values) => save.mutate(values))

  return (
    <Card title={t('privacy.title')} className={styles.card}>
      <p className={styles.text}>{t('privacy.intro')}</p>
      <form className={formStyles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
        <fieldset className={formStyles.choices}>
          <legend>{t('privacy.chooseLegend')}</legend>
          {choices.map((choice) => (
            <label key={choice} className={formStyles.check}>
              <input type="checkbox" {...register(choice)} />
              {t(`privacy.${choice}`)}
            </label>
          ))}
        </fieldset>
        {save.isError && <Alert tone="error">{t('errors.privacyNotSaved')}</Alert>}
        {save.isSuccess && !formState.isDirty && <Alert tone="success">{t('privacy.saved')}</Alert>}
        <div className={formStyles.buttons}>
          <Button type="submit" disabled={save.isPending}>
            {save.isPending ? t('buyer.saving') : t('privacy.save')}
          </Button>
        </div>
      </form>
      <CardSubheading className={styles.text}>{t('privacy.previewTitle')}</CardSubheading>
      <dl className={styles.details} aria-live="polite">
        {shown.map(([name, value]) => (
          <div key={name}>
            <dt>{t(`privacy.detail.${name}`)}</dt>
            <dd>{value ?? t('privacy.hidden')}</dd>
          </div>
        ))}
      </dl>
    </Card>
  )
}
