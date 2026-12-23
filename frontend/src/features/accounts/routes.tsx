import type { RouteObject } from 'react-router'
import { RegisterPage } from './pages/RegisterPage'
import { SignInPage } from './pages/SignInPage'

/** Sign-up and sign-in pages (ATC-001, ATC-002), placed at the top level by app/router.tsx. */
export const accountsRoutes: RouteObject[] = [
  { path: 'register', element: <RegisterPage /> },
  { path: 'sign-in', element: <SignInPage /> },
]
