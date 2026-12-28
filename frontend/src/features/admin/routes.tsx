import type { RouteObject } from 'react-router'
import { AdminHomePage } from './pages/AdminHomePage'
import { AuditLogPage } from './pages/AuditLogPage'
import { DataStatusPage } from './pages/DataStatusPage'
import { MasterListsPage } from './pages/MasterListsPage'
import { ModerationListingsPage } from './pages/ModerationListingsPage'
import { ReportsPage } from './pages/ReportsPage'
import { VerificationPage } from './pages/VerificationPage'

/**
 * Pages of the admin feature, placed under /admin by app/router.tsx.
 * Only administrators may open them (ATC-009).
 */
export const adminRoutes: RouteObject[] = [
  { index: true, element: <AdminHomePage /> },
  // Who asked to be verified (ATC-090, ATC-091)
  { path: 'verifications', element: <VerificationPage /> },
  // Reported listings and users (ATC-092)
  { path: 'reports', element: <ReportsPage /> },
  // Every public listing, to hide or remove one (ATC-093)
  { path: 'listings', element: <ModerationListingsPage /> },
  { path: 'master-lists', element: <MasterListsPage /> },
  // Whether prices and weather are fresh (ATC-094)
  { path: 'data-status', element: <DataStatusPage /> },
  // Who changed what, when and why (ATC-097)
  { path: 'audit-logs', element: <AuditLogPage /> },
]
