import type { RouteObject } from 'react-router'
import { DataStatusPage } from './pages/DataStatusPage'
import { MasterListsPage } from './pages/MasterListsPage'

/**
 * Pages of the admin feature, placed under /admin by app/router.tsx.
 * The role guard (administrators only) comes with the sign-in work (ATC-009); the server
 * already refuses everyone else.
 */
export const adminRoutes: RouteObject[] = [
  { path: 'master-lists', element: <MasterListsPage /> },
  // Whether prices and weather are fresh (ATC-094)
  { path: 'data-status', element: <DataStatusPage /> },
]
