import type { RouteObject } from 'react-router'
import { lazyPage } from '../../lib/lazyPage'

/** Placed at the top level by app/router.tsx, which lets only signed-in users in. */
export const notificationsRoutes: RouteObject[] = [
  {
    path: 'notifications',
    lazy: lazyPage(() => import('./pages/NotificationsPage'), 'NotificationsPage'),
  },
]
