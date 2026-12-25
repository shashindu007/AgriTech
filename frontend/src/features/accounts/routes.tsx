import type { RouteObject } from 'react-router'
import { ApplicationPage } from './pages/ApplicationPage'
import { ProfilePage } from './pages/ProfilePage'
import { RegisterPage } from './pages/RegisterPage'
import { SignInPage } from './pages/SignInPage'

/** Sign-up and sign-in pages (ATC-001, ATC-002), placed at the top level by app/router.tsx. */
export const accountsRoutes: RouteObject[] = [
  { path: 'register', element: <RegisterPage /> },
  { path: 'sign-in', element: <SignInPage /> },
]

/** The user's own account; app/router.tsx lets only signed-in users in. */
export const ownAccountRoutes: RouteObject[] = [
  { path: 'profile', element: <ProfilePage /> },
  { path: 'application', element: <ApplicationPage /> },
]
