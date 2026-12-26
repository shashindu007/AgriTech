import type { RouteObject } from 'react-router'
import { AdminHomePage } from './pages/AdminHomePage'
import { AuditLogPage } from './pages/AuditLogPage'
import { DataStatusPage } from './pages/DataStatusPage'
import { MasterListsPage } from './pages/MasterListsPage'

/**
 * Pages of the admin feature, placed under /admin by app/router.tsx.
 * Only administrators may open them (ATC-009).
 */
export const adminRoutes: RouteObject[] = [
  { index: true, element: <AdminHomePage /> },
  { path: 'master-lists', element: <MasterListsPage /> },
  // Whether prices and weather are fresh (ATC-094)
  { path: 'data-status', element: <DataStatusPage /> },
  // Who changed what, when and why (ATC-097)
  { path: 'audit-logs', element: <AuditLogPage /> },
]
