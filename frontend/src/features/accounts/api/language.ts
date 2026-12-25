// Saves the language on the account (ATC-005), so every phone opens in it after signing in.
import { useMutation } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { toServerLanguage, type Language } from '../../../i18n/languages'
import { useSessionStore } from '../../../stores/session'

type User = components['schemas']['UserResponse']

export function useSaveLanguage() {
  return useMutation({
    mutationFn: (language: Language) =>
      api.put<User>('/api/accounts/me/language', { language: toServerLanguage(language) }),
    onSuccess: (saved) =>
      useSessionStore.setState(({ user }) => ({
        user:
          user && user.id === saved.id
            ? { ...user, preferredLanguage: saved.preferredLanguage }
            : user,
      })),
    // A choice is small and should not be lost on a weak connection
    retry: 2,
  })
}

/**
 * What the language switch does for a signed-in user: the page changes at once, and the choice is
 * saved on the account. Signed out, the choice stays on this phone only.
 */
export function useLanguageChoice() {
  const save = useSaveLanguage()
  const user = useSessionStore((state) => state.user)
  return (language: Language) => {
    if (user && user.preferredLanguage !== toServerLanguage(language)) save.mutate(language)
  }
}
