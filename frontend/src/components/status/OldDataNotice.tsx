import type { UseQueryResult } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { formatUpdatedAt } from '../../lib/format'
import { hasOldData } from '../../lib/queryProblems'
import { Alert, Button } from '../ui'

type OldDataNoticeProps = {
  /** The queries behind what is on the screen */
  queries: readonly Pick<UseQueryResult, 'data' | 'error' | 'dataUpdatedAt' | 'refetch'>[]
}

/**
 * Says that what is on the screen may be old, and when it was loaded (ATC-103). Shows nothing
 * while everything is up to date, so a page can always include it.
 */
export function OldDataNotice({ queries }: Readonly<OldDataNoticeProps>) {
  const { t } = useTranslation()
  const old = queries.filter(hasOldData)
  if (old.length === 0) return null

  const loadedAt = new Date(Math.min(...old.map((query) => query.dataUpdatedAt)))
  return (
    <Alert title={t('oldData.title')}>
      <p>{t('oldData.text', { time: formatUpdatedAt(loadedAt.toISOString()) })}</p>
      <Button variant="secondary" onClick={() => old.forEach((query) => void query.refetch())}>
        {t('oldData.tryAgain')}
      </Button>
    </Alert>
  )
}
