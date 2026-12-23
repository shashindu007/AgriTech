import type { RouteObject } from 'react-router'
import { MyCropsPage } from './pages/MyCropsPage'

/**
 * Pages of the crops feature (ATC-016), placed under /farm by app/router.tsx. The server lets
 * only farmers in; the role guard on the route comes with ATC-009.
 */
export const cropsRoutes: RouteObject[] = [{ path: 'crops', element: <MyCropsPage /> }]
