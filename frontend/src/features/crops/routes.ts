import type { ReactNode } from 'react'
import type { RouteObject } from 'react-router'
import { lazyPage } from '../../lib/lazyPage'
import type { TaskWeatherComponent } from './pages/RemindersPage'

/**
 * Pages of the crops feature (ATC-016, ATC-036), placed under /farm by app/router.tsx. Only
 * farmers may open them (ATC-009).
 * @param weatherAlerts shown above the crops (ATC-034). Features do not import each other, so
 * app/router.tsx connects them.
 * @param TaskWeather shown beside each open reminder with a plot (ATC-037)
 */
export const cropsRoutes = (
  weatherAlerts: ReactNode,
  TaskWeather: TaskWeatherComponent,
): RouteObject[] => [
  {
    path: 'crops',
    lazy: lazyPage(() => import('./pages/MyCropsPage'), 'MyCropsPage', { weatherAlerts }),
  },
  // Finished crops (ATC-025)
  {
    path: 'crops/history',
    lazy: lazyPage(() => import('./pages/PreviousCropsPage'), 'PreviousCropsPage'),
  },
  {
    path: 'reminders',
    lazy: lazyPage(() => import('./pages/RemindersPage'), 'RemindersPage', { TaskWeather }),
  },
  // The farm calendar (ATC-024)
  {
    path: 'calendar',
    lazy: lazyPage(() => import('./pages/FarmCalendarPage'), 'FarmCalendarPage'),
  },
]
