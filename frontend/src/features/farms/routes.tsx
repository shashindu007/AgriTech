import type { RouteObject } from 'react-router'
import { MyFarmPage } from './pages/MyFarmPage'

/**
 * Pages of the farms feature (ATC-010), placed under /farm by app/router.tsx. Only farmers may open them (ATC-009).
 */
export const farmsRoutes: RouteObject[] = [{ index: true, element: <MyFarmPage /> }]
