import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button, Card, PageHeader } from '../../../components/ui'
import { isNoAccess } from '../../../lib/queryProblems'
import { useSessionStore } from '../../../stores/session'
import { usePreferences, useSavePreferences } from '../api/preferences'
import { ALWAYS_ON, groupsFor, type ChoiceType } from '../components/preferenceGroups'
import styles from './NotificationSettingsPage.module.css'

type Choices = Record<ChoiceType, boolean>

/**
 * What the user is told about in the app (ATC-086). News about their own account is only shown
 * here, because nobody may miss it. Email and push follow in Release 2.
 */
export function NotificationSettingsPage() {
  const { t } = useTranslation('notifications')
  const preferences = usePreferences()

  const content = () => {
    if (preferences.data && !isNoAccess(preferences.error)) {
      return <SettingsForm items={preferences.data.items ?? []} />
    }
    return preferences.isError ? (
      <Alert tone="error" title={t('settings.loadErrorTitle')}>
        <p>{t('page.loadErrorText')}</p>
        <Button variant="secondary" onClick={() => void preferences.refetch()}>
          {t('page.retry')}
        </Button>
      </Alert>
    ) : (
      <p role="status">{t('page.loading')}</p>
    )
  }

  return (
    <div className={styles.page}>
      <Link to="/notifications" className={styles.back}>
        {t('settings.back')}
      </Link>
      <PageHeader title={t('settings.title')} subtitle={t('settings.intro')} />
      <OldDataNotice queries={[preferences]} />
      {content()}
    </div>
  )
}

function SettingsForm({
  items,
}: Readonly<{ items: readonly { type?: string; inApp?: boolean }[] }>) {
  const { t } = useTranslation('notifications')
  const user = useSessionStore((state) => state.user)
  const save = useSavePreferences()
  const isOn = (type: ChoiceType) => items.find((item) => item.type === type)?.inApp ?? true
  const { register, handleSubmit, formState } = useForm<Choices>({
    values: {
      CROP_REMINDER: isOn('CROP_REMINDER'),
      WEATHER_ALERT: isOn('WEATHER_ALERT'),
      PRICE_ALERT: isOn('PRICE_ALERT'),
      OFFER_UPDATE: isOn('OFFER_UPDATE'),
      ORDER_STATUS: isOn('ORDER_STATUS'),
      GUIDANCE_REVIEW: isOn('GUIDANCE_REVIEW'),
    },
  })
  const groups = groupsFor(user)

  // Only what is on the screen is saved, so nothing changes that the user did not see
  const onSubmit = handleSubmit((values) =>
    save.mutate({
      choices: groups
        .flatMap((group): readonly ChoiceType[] => group.types)
        .map((type) => ({ type, inApp: values[type] })),
    }),
  )

  return (
    <>
      {groups.length > 0 && (
        <Card title={t('settings.chooseTitle')}>
          <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
            {groups.map((group) => (
              <fieldset key={group.name} className={styles.group}>
                <legend>{t(`settings.group.${group.name}`)}</legend>
                {group.types.map((type) => (
                  <label key={type} className={styles.choice}>
                    <input
                      type="checkbox"
                      aria-describedby={`about-${type}`}
                      aria-labelledby={`name-${type}`}
                      {...register(type)}
                    />
                    <span>
                      <span id={`name-${type}`} className={styles.name}>
                        {t(`settings.type.${type}.name`)}
                      </span>
                      <span id={`about-${type}`} className={styles.about}>
                        {t(`settings.type.${type}.about`)}
                      </span>
                    </span>
                  </label>
                ))}
              </fieldset>
            ))}
            {save.isError && <Alert tone="error">{t('settings.notSaved')}</Alert>}
            {save.isSuccess && !formState.isDirty && (
              <Alert tone="success">{t('settings.saved')}</Alert>
            )}
            <Button type="submit" className={styles.save} disabled={save.isPending}>
              {save.isPending ? t('settings.saving') : t('settings.save')}
            </Button>
          </form>
        </Card>
      )}
      <Card title={t('settings.alwaysTitle')}>
        <p className={styles.text}>{t('settings.alwaysText')}</p>
        <ul className={styles.always}>
          {ALWAYS_ON.map((type) => (
            <li key={type}>
              <span className={styles.name}>{t(`settings.type.${type}.name`)}</span>
              <span className={styles.about}>{t(`settings.type.${type}.about`)}</span>
            </li>
          ))}
        </ul>
      </Card>
    </>
  )
}
