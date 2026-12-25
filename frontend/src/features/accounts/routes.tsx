import type { RouteObject } from 'react-router'
import { ApplicationPage } from './pages/ApplicationPage'
import { ForgotPasswordPage } from './pages/ForgotPasswordPage'
import { ProfilePage } from './pages/ProfilePage'
import { RegisterPage } from './pages/RegisterPage'
import { ResetPasswordPage } from './pages/ResetPasswordPage'
import { SignInPage } from './pages/SignInPage'

/**
 * Sign-up, sign-in and a forgotten password (ATC-001, ATC-002, ATC-003), placed at the top level by
 * app/router.tsx.
 */
export const accountsRoutes: RouteObject[] = [
  { path: 'register', element: <RegisterPage /> },
  { path: 'sign-in', element: <SignInPage /> },
  { path: 'forgot-password', element: <ForgotPasswordPage /> },
  { path: 'reset-password', element: <ResetPasswordPage /> },
]

/** The user's own account; app/router.tsx lets only signed-in users in. */
export const ownAccountRoutes: RouteObject[] = [
  { path: 'profile', element: <ProfilePage /> },
  { path: 'application', element: <ApplicationPage /> },
]
