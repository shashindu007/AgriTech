import type { RouteObject } from 'react-router'
import { lazyPage } from '../../lib/lazyPage'

/**
 * Pages of the admin feature, placed under /admin by app/router.tsx.
 * Only administrators may open them (ATC-009).
 */
export const adminRoutes: RouteObject[] = [
  { index: true, lazy: lazyPage(() => import('./pages/AdminHomePage'), 'AdminHomePage') },
  // Who asked to be verified (ATC-090, ATC-091)
  {
    path: 'verifications',
    lazy: lazyPage(() => import('./pages/VerificationPage'), 'VerificationPage'),
  },
  // Reported listings and users (ATC-092)
  { path: 'reports', lazy: lazyPage(() => import('./pages/ReportsPage'), 'ReportsPage') },
  // Every public listing, to hide or remove one (ATC-093)
  {
    path: 'listings',
    lazy: lazyPage(() => import('./pages/ModerationListingsPage'), 'ModerationListingsPage'),
  },
  // Products of dealers that wait for a review (ATC-084)
  {
    path: 'products',
    lazy: lazyPage(() => import('./pages/ProductReviewPage'), 'ProductReviewPage'),
  },
  {
    path: 'master-lists',
    lazy: lazyPage(() => import('./pages/MasterListsPage'), 'MasterListsPage'),
  },
  // How the platform is used (ATC-096)
  { path: 'statistics', lazy: lazyPage(() => import('./pages/StatisticsPage'), 'StatisticsPage') },
  // Whether prices and weather are fresh (ATC-094)
  { path: 'data-status', lazy: lazyPage(() => import('./pages/DataStatusPage'), 'DataStatusPage') },
  // Who changed what, when and why (ATC-097)
  { path: 'audit-logs', lazy: lazyPage(() => import('./pages/AuditLogPage'), 'AuditLogPage') },
  // What happened to one offer and its order (ATC-075)
  { path: 'trades', lazy: lazyPage(() => import('./pages/TradeHistoryPage'), 'TradeHistoryPage') },
]
