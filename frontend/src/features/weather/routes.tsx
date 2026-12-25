import type { RouteObject } from 'react-router'
import { AdminWarningsPage } from './pages/AdminWarningsPage'
import { WeatherPage } from './pages/WeatherPage'

/** Pages of the weather feature, placed under /weather by app/router.tsx. */
export const weatherRoutes: RouteObject[] = [{ index: true, element: <WeatherPage /> }]

/**
 * Admin page for official warnings (ATC-035), placed under /admin/weather by app/router.tsx.
 * Only administrators may open them (ATC-009).
 */
export const adminWeatherRoutes: RouteObject[] = [{ index: true, element: <AdminWarningsPage /> }]
