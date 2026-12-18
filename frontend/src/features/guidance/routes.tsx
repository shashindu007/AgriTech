import type { RouteObject } from 'react-router'
import { AdminGuidanceArticlePage, AdminGuidanceNewPage } from './pages/AdminGuidanceArticlePage'
import { AdminGuidanceListPage } from './pages/AdminGuidanceListPage'
import { GuidanceArticlePage } from './pages/GuidanceArticlePage'
import { GuidanceListPage } from './pages/GuidanceListPage'

/** Pages of the guidance feature, placed under /guidance by app/router.tsx. */
export const guidanceRoutes: RouteObject[] = [
  { index: true, element: <GuidanceListPage /> },
  { path: ':id', element: <GuidanceArticlePage /> },
]

/**
 * Admin pages to write, review and publish guidance (ATC-042), placed under /admin/guidance by
 * app/router.tsx. The server lets only administrators in; the role guard on the route comes with
 * ATC-009.
 */
export const adminGuidanceRoutes: RouteObject[] = [
  { index: true, element: <AdminGuidanceListPage /> },
  { path: 'new', element: <AdminGuidanceNewPage /> },
  { path: ':id', element: <AdminGuidanceArticlePage /> },
]
