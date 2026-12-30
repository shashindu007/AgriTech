import { useTranslation } from 'react-i18next'
import { Alert, Badge, Button, Card } from '../../../components/ui'
import { usePushDevice, useTurnOffPush, useTurnOnPush } from '../api/push'
import styles from './PushDeviceCard.module.css'

/**
 * Push messages on this phone or computer (ATC-088). The browser asks for permission only after the
 * user tapped the button, because a "no" can be changed only in the settings of the browser.
 */
export function PushDeviceCard({ serverKey }: Readonly<{ serverKey: string }>) {
  const { t } = useTranslation('notifications')
  const device = usePushDevice(serverKey)
  const turnOn = useTurnOnPush(serverKey)
  const turnOff = useTurnOffPush()
  const state = device.data

  const change = () => {
    turnOn.reset()
    turnOff.reset()
    ;(state === 'on' ? turnOff : turnOn).mutate()
  }

  const button = () => {
    if (turnOn.isPending) return t('push.turningOn')
    if (turnOff.isPending) return t('push.turningOff')
    return state === 'on' ? t('push.turnOff') : t('push.turnOn')
  }

  return (
    <Card
      title={t('push.title')}
      action={state === 'on' && <Badge tone="green">{t('push.on')}</Badge>}
    >
      <div className={styles.content}>
        <p className={styles.text}>{t('push.about')}</p>
        {device.isPending && <p role="status">{t('page.loading')}</p>}
        {(device.isError || state === 'unsupported') && <Alert>{t('push.unsupported')}</Alert>}
        {state === 'needsHomeScreen' && (
          <Alert title={t('push.homeScreenTitle')}>{t('push.homeScreenText')}</Alert>
        )}
        {state === 'blocked' && (
          <Alert title={t('push.blockedTitle')}>{t('push.blockedText')}</Alert>
        )}
        {(state === 'on' || state === 'off') && (
          <>
            {turnOn.isError && <Alert tone="error">{t('push.notTurnedOn')}</Alert>}
            {turnOff.isError && <Alert tone="error">{t('push.notTurnedOff')}</Alert>}
            {turnOn.data?.state === 'off' && <Alert>{t('push.noAnswer')}</Alert>}
            {turnOn.isSuccess && state === 'on' && (
              <Alert tone="success">{t('push.turnedOn')}</Alert>
            )}
            {turnOff.isSuccess && state === 'off' && (
              <Alert tone="success">{t('push.turnedOff')}</Alert>
            )}
            <Button
              variant={state === 'on' ? 'secondary' : 'primary'}
              className={styles.button}
              onClick={change}
              disabled={turnOn.isPending || turnOff.isPending}
            >
              {button()}
            </Button>
          </>
        )}
      </div>
    </Card>
  )
}
