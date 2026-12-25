// Who is signed in, for this browser tab only.
// The access token ("short pass") lives in memory and is gone when the tab closes.
// Never copy it to localStorage or sessionStorage: an injected script could read it there.
// The long-lived refresh token is an HttpOnly cookie that scripts cannot read at all.
import { create } from 'zustand'
import type { components } from '../api/generated/schema'

export type SessionUser = components['schemas']['UserResponse']

/** The role names of the server (accounts module, Role) */
export type Role = 'FARMER' | 'BUYER' | 'DEALER' | 'OFFICER' | 'ADMIN'

/** Whether the user has at least one of these roles; never when nobody is signed in. */
export function hasAnyRole(user: SessionUser | null, roles: readonly Role[]): boolean {
  return roles.some((role) => user?.roles?.includes(role))
}

/** Someone who waits for approval as a dealer or officer (ATC-008): no menu fits them yet. */
export function hasNoRole(user: SessionUser | null): boolean {
  return user !== null && !user.roles?.length
}

/**
 * checking = the page just opened and the server is asked whether a session is still open;
 * unreachable = the server could not be asked (no internet), so we do not know yet.
 */
export type SessionStatus = 'checking' | 'signedIn' | 'signedOut' | 'unreachable'

type SessionState = {
  status: SessionStatus
  accessToken: string | null
  /** Name and roles, to show the right menus. The server checks every request itself. */
  user: SessionUser | null
  signIn: (token: string, user: SessionUser) => void
  setAccessToken: (token: string) => void
  setUnreachable: () => void
  clear: () => void
}

export const useSessionStore = create<SessionState>()((set) => ({
  status: 'checking',
  accessToken: null,
  user: null,
  signIn: (token, user) => set({ status: 'signedIn', accessToken: token, user }),
  setAccessToken: (token) => set({ status: 'signedIn', accessToken: token }),
  setUnreachable: () => set({ status: 'unreachable' }),
  clear: () => set({ status: 'signedOut', accessToken: null, user: null }),
}))
