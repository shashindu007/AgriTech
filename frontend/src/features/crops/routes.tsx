import type { ReactNode } from 'react'
import type { RouteObject } from 'react-router'
import { FarmCalendarPage } from './pages/FarmCalendarPage'
import { MyCropsPage } from './pages/MyCropsPage'
import { RemindersPage } from './pages/RemindersPage'

/**
 * Pages of the crops feature (ATC-016, ATC-036), placed under /farm by app/router.tsx. Only
 * farmers may open them (ATC-009).
 * @param weatherAlerts shown above the crops (ATC-034). Features do not import each other, so
 * app/router.tsx connects them.
 */
export const cropsRoutes = (weatherAlerts: ReactNode): RouteObject[] => [
  { path: 'crops', element: <MyCropsPage weatherAlerts={weatherAlerts} /> },
  { path: 'reminders', element: <RemindersPage /> },
  // The farm calendar (ATC-024)
  { path: 'calendar', element: <FarmCalendarPage /> },
]
