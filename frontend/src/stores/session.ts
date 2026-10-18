// Who is signed in, for this browser tab only.
// The access token ("short pass") lives in memory and is gone when the tab closes.
// Never copy it to localStorage or sessionStorage: an injected script could read it there.
// The long-lived refresh token is an HttpOnly cookie that scripts cannot read at all.
import { create } from 'zustand'

type SessionState = {
  accessToken: string | null
  setAccessToken: (token: string) => void
  clear: () => void
}

export const useSessionStore = create<SessionState>()((set) => ({
  accessToken: null,
  setAccessToken: (token) => set({ accessToken: token }),
  clear: () => set({ accessToken: null }),
}))
