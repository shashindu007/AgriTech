import type { RouteObject } from 'react-router'
import { lazyPage } from '../../lib/lazyPage'

/** Placed at the top level by app/router.tsx, which lets only signed-in users in. */
export const notificationsRoutes: RouteObject[] = [
  {
    path: 'notifications',
    lazy: lazyPage(() => import('./pages/NotificationsPage'), 'NotificationsPage'),
  },
  {
    path: 'notifications/settings',
    lazy: lazyPage(() => import('./pages/NotificationSettingsPage'), 'NotificationSettingsPage'),
  },
]

/** The link in every email (ATC-087). It works without signing in. */
export const unsubscribeRoutes: RouteObject[] = [
  {
    path: 'unsubscribe',
    lazy: lazyPage(() => import('./pages/UnsubscribePage'), 'UnsubscribePage'),
  },
]
