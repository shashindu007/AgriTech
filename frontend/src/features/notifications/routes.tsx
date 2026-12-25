import type { RouteObject } from 'react-router'
import { NotificationsPage } from './pages/NotificationsPage'

/** Placed at the top level by app/router.tsx, which lets only signed-in users in. */
export const notificationsRoutes: RouteObject[] = [
  { path: 'notifications', element: <NotificationsPage /> },
]
