import type { RouteObject } from 'react-router'
import { WeatherPage } from './pages/WeatherPage'

/** Pages of the weather feature, placed under /weather by app/router.tsx. */
export const weatherRoutes: RouteObject[] = [{ index: true, element: <WeatherPage /> }]
