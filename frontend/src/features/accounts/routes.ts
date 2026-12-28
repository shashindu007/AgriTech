import type { RouteObject } from 'react-router'
import { lazyPage } from '../../lib/lazyPage'

/**
 * Sign-up, sign-in and a forgotten password (ATC-001, ATC-002, ATC-003), placed at the top level by
 * app/router.tsx.
 */
export const accountsRoutes: RouteObject[] = [
  { path: 'register', lazy: lazyPage(() => import('./pages/RegisterPage'), 'RegisterPage') },
  { path: 'sign-in', lazy: lazyPage(() => import('./pages/SignInPage'), 'SignInPage') },
  {
    path: 'forgot-password',
    lazy: lazyPage(() => import('./pages/ForgotPasswordPage'), 'ForgotPasswordPage'),
  },
  {
    path: 'reset-password',
    lazy: lazyPage(() => import('./pages/ResetPasswordPage'), 'ResetPasswordPage'),
  },
]

/** The user's own account; app/router.tsx lets only signed-in users in. */
export const ownAccountRoutes: RouteObject[] = [
  { path: 'profile', lazy: lazyPage(() => import('./pages/ProfilePage'), 'ProfilePage') },
  {
    path: 'application',
    lazy: lazyPage(() => import('./pages/ApplicationPage'), 'ApplicationPage'),
  },
]
