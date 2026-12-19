import type { RouteObject } from 'react-router'
import { MyFarmPage } from './pages/MyFarmPage'

/**
 * Pages of the farms feature (ATC-010), placed under /farm by app/router.tsx. The server lets
 * only farmers in; the role guard on the route comes with ATC-009.
 */
export const farmsRoutes: RouteObject[] = [{ index: true, element: <MyFarmPage /> }]
