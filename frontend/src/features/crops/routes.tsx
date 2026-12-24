import type { ReactNode } from 'react'
import type { RouteObject } from 'react-router'
import { FarmCalendarPage } from './pages/FarmCalendarPage'
import { MyCropsPage } from './pages/MyCropsPage'
import { PreviousCropsPage } from './pages/PreviousCropsPage'
import { RemindersPage, type TaskWeatherComponent } from './pages/RemindersPage'

/**
 * Pages of the crops feature (ATC-016, ATC-036), placed under /farm by app/router.tsx. The server lets
 * only farmers in; the role guard on the route comes with ATC-009.
 * @param weatherAlerts shown above the crops (ATC-034). Features do not import each other, so
 * app/router.tsx connects them.
 * @param TaskWeather shown beside each open reminder with a plot (ATC-037)
 */
export const cropsRoutes = (
  weatherAlerts: ReactNode,
  TaskWeather: TaskWeatherComponent,
): RouteObject[] => [
  { path: 'crops', element: <MyCropsPage weatherAlerts={weatherAlerts} /> },
  // Finished crops (ATC-025)
  { path: 'crops/history', element: <PreviousCropsPage /> },
  { path: 'reminders', element: <RemindersPage TaskWeather={TaskWeather} /> },
  // The farm calendar (ATC-024)
  { path: 'calendar', element: <FarmCalendarPage /> },
]
