import { turnOffPush } from '../lib/push'
import { useSessionStore } from '../stores/session'

/**
 * Many families share one phone: news for one person must never show for the next one (ATC-088). It
 * watches the session, so it also works when the session ended by itself or someone else signed in
 * in another tab. The server forgets the browser after the next message that finds nobody.
 */
export function turnOffPushAtSignOut(): () => void {
  return useSessionStore.subscribe((now, before) => {
    const signedOut = now.status === 'signedOut' && before.status !== 'signedOut'
    const someoneElse = before.user !== null && now.user !== null && now.user.id !== before.user.id
    if (signedOut || someoneElse) {
      // Nobody can do anything about a problem here, and signing out must go on
      turnOffPush().catch(() => {})
    }
  })
}
