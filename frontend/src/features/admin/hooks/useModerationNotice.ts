import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { useModerate, type Moderation } from '../api/moderationQueries'

type Notice = { tone: 'success' | 'error' | 'warning'; text: string }

/** Saves a decision and says how it went, for the reports and the listings page. */
export function useModerationNotice() {
  const { t } = useTranslation('admin')
  const moderate = useModerate()
  const [notice, setNotice] = useState<Notice | null>(null)

  const onModerate = (moderation: Moderation) => {
    setNotice(null)
    moderate.mutate(moderation, {
      onSuccess: () =>
        setNotice({ tone: 'success', text: t(`moderation.saved.${moderation.action}`) }),
      onError: (error) => {
        const changed = error instanceof ApiError && [404, 409].includes(error.status)
        setNotice(
          changed
            ? { tone: 'warning', text: t('moderation.stale') }
            : { tone: 'error', text: t('moderation.failed') },
        )
      },
    })
  }

  return { notice, clearNotice: () => setNotice(null), saving: moderate.isPending, onModerate }
}
