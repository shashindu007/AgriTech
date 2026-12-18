import type { RouteObject } from 'react-router'
import { GuidanceArticlePage } from './pages/GuidanceArticlePage'
import { GuidanceListPage } from './pages/GuidanceListPage'

/** Pages of the guidance feature, placed under /guidance by app/router.tsx. */
export const guidanceRoutes: RouteObject[] = [
  { index: true, element: <GuidanceListPage /> },
  { path: ':id', element: <GuidanceArticlePage /> },
]
