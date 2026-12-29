import { create } from 'zustand'

/** Whether the last change of language failed, for LanguageLoadNote. */
export const useLanguageLoadStore = create<{ failed: boolean }>(() => ({ failed: false }))
