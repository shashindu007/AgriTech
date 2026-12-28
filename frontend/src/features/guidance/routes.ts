import type { RouteObject } from 'react-router'
import { lazyPage } from '../../lib/lazyPage'

/** Pages of the guidance feature, placed under /guidance by app/router.tsx. */
export const guidanceRoutes: RouteObject[] = [
  { index: true, lazy: lazyPage(() => import('./pages/GuidanceListPage'), 'GuidanceListPage') },
  {
    path: ':id',
    lazy: lazyPage(() => import('./pages/GuidanceArticlePage'), 'GuidanceArticlePage'),
  },
]

/**
 * Local advice of the signed-in officer (ATC-041), placed under /guidance/mine by app/router.tsx.
 * Only agricultural officers may open it.
 */
export const officerGuidanceRoutes: RouteObject[] = [
  {
    index: true,
    lazy: lazyPage(() => import('./pages/MyGuidanceListPage'), 'MyGuidanceListPage'),
  },
  {
    path: 'new',
    lazy: lazyPage(() => import('./pages/MyGuidanceArticlePage'), 'MyGuidanceNewPage'),
  },
  {
    path: ':id',
    lazy: lazyPage(() => import('./pages/MyGuidanceArticlePage'), 'MyGuidanceArticlePage'),
  },
]

/** Announcements for every signed-in user (ATC-095), placed under /announcements by app/router.tsx. */
export const announcementRoutes: RouteObject[] = [
  { index: true, lazy: lazyPage(() => import('./pages/AnnouncementsPage'), 'AnnouncementsPage') },
]

/** Where administrators publish them, placed under /admin/announcements. */
export const adminAnnouncementRoutes: RouteObject[] = [
  {
    index: true,
    lazy: lazyPage(() => import('./pages/AdminAnnouncementsPage'), 'AdminAnnouncementsPage'),
  },
]

/**
 * Admin pages to write, review and publish guidance (ATC-042), placed under /admin/guidance by
 * app/router.tsx. Only administrators may open them (ATC-009).
 */
export const adminGuidanceRoutes: RouteObject[] = [
  {
    index: true,
    lazy: lazyPage(() => import('./pages/AdminGuidanceListPage'), 'AdminGuidanceListPage'),
  },
  {
    path: 'new',
    lazy: lazyPage(() => import('./pages/AdminGuidanceArticlePage'), 'AdminGuidanceNewPage'),
  },
  {
    path: ':id',
    lazy: lazyPage(() => import('./pages/AdminGuidanceArticlePage'), 'AdminGuidanceArticlePage'),
  },
]
