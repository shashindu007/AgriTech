import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button, Card, PageHeader } from '../../../components/ui'
import { isNoAccess } from '../../../lib/queryProblems'
import { useSessionStore } from '../../../stores/session'
import { usePreferences, useSavePreferences, type Preferences } from '../api/preferences'
import { usePushKey } from '../api/push'
import { PushDeviceCard } from '../components/PushDeviceCard'
import { groupsFor, isAlwaysOn, type ChoiceType } from '../components/preferenceGroups'
import styles from './NotificationSettingsPage.module.css'

type Choices = Record<ChoiceType, { inApp: boolean; email: boolean; push: boolean }>

/**
 * What the user is told about in the app (ATC-086), by email (ATC-087) and on their devices
 * (ATC-088). News about their own account is always in the app, because nobody may miss it.
 */
export function NotificationSettingsPage() {
  const { t } = useTranslation('notifications')
  const preferences = usePreferences()
  const pushKey = usePushKey()

  const content = () => {
    if (preferences.data && !isNoAccess(preferences.error)) {
      return (
        <>
          {pushKey && <PushDeviceCard serverKey={pushKey} />}
          <SettingsForm items={preferences.data.items ?? []} withPush={pushKey !== null} />
        </>
      )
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
  withPush,
}: Readonly<{
  items: NonNullable<Preferences['items']>
  /** Whether this server can send push messages */
  withPush: boolean
}>) {
  const { t } = useTranslation('notifications')
  const user = useSessionStore((state) => state.user)
  const save = useSavePreferences()
  const saved = (type: ChoiceType) => {
    const item = items.find((one) => one.type === type)
    return { inApp: item?.inApp ?? true, email: item?.email ?? false, push: item?.push ?? true }
  }
  const { control, register, handleSubmit, setValue, formState } = useForm<Choices>({
    values: {
      CROP_REMINDER: saved('CROP_REMINDER'),
      WEATHER_ALERT: saved('WEATHER_ALERT'),
      PRICE_ALERT: saved('PRICE_ALERT'),
      OFFER_UPDATE: saved('OFFER_UPDATE'),
      ORDER_STATUS: saved('ORDER_STATUS'),
      GUIDANCE_REVIEW: saved('GUIDANCE_REVIEW'),
      VERIFICATION_RESULT: saved('VERIFICATION_RESULT'),
      MODERATION: saved('MODERATION'),
    },
  })
  const values = useWatch({ control })
  const groups = groupsFor(user)

  // Only what is on the screen is saved, so nothing changes that the user did not see
  const onSubmit = handleSubmit((choices) =>
    save.mutate({
      choices: groups
        .flatMap((group): readonly ChoiceType[] => group.types)
        .map((type) => {
          const { push, ...shown } = choices[type]
          return { type, ...shown, ...(withPush && { push }) }
        }),
    }),
  )

  return (
    <Card title={t('settings.chooseTitle')}>
      <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
        <p className={styles.text}>
          {user?.email ? t('settings.emailTo', { email: user.email }) : t('settings.emailCopy')}{' '}
          {t('settings.emailLimit')}
        </p>
        {withPush && <p className={styles.text}>{t('settings.pushAbout')}</p>}
        {groups.map((group) => (
          <fieldset key={group.name} className={styles.group}>
            <legend>{t(`settings.group.${group.name}`)}</legend>
            {group.name === 'account' && (
              <p className={styles.about}>{t('settings.accountText')}</p>
            )}
            {group.types.map((type) => (
              <div key={type} className={styles.news}>
                <span id={`name-${type}`} className={styles.name}>
                  {t(`settings.type.${type}.name`)}
                </span>
                <span id={`about-${type}`} className={styles.about}>
                  {t(`settings.type.${type}.about`)}
                </span>
                <div className={styles.ways}>
                  {isAlwaysOn(type) ? (
                    <span className={styles.always}>{t('settings.always')}</span>
                  ) : (
                    <label className={styles.way}>
                      <input
                        type="checkbox"
                        aria-labelledby={`name-${type} app-${type}`}
                        aria-describedby={`about-${type}`}
                        {...register(`${type}.inApp`, {
                          // Nothing else without the app: show it at once, not only after saving
                          onChange: (event: { target: { checked: boolean } }) => {
                            if (!event.target.checked) {
                              setValue(`${type}.email`, false, { shouldDirty: true })
                              setValue(`${type}.push`, false, { shouldDirty: true })
                            }
                          },
                        })}
                      />
                      <span id={`app-${type}`}>{t('settings.inApp')}</span>
                    </label>
                  )}
                  <label className={styles.way}>
                    <input
                      type="checkbox"
                      aria-labelledby={`name-${type} email-${type}`}
                      aria-describedby={`about-${type}`}
                      {...register(`${type}.email`)}
                      disabled={!values[type]?.inApp}
                    />
                    <span id={`email-${type}`}>{t('settings.email')}</span>
                  </label>
                  {withPush && (
                    <label className={styles.way}>
                      <input
                        type="checkbox"
                        aria-labelledby={`name-${type} push-${type}`}
                        aria-describedby={`about-${type}`}
                        {...register(`${type}.push`)}
                        disabled={!values[type]?.inApp}
                      />
                      <span id={`push-${type}`}>{t('settings.push')}</span>
                    </label>
                  )}
                </div>
              </div>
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
  )
}
