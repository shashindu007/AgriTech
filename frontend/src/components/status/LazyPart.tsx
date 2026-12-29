import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert, Button } from '../ui'

type LazyPartProps<Module> = {
  /** Names the code, so it is downloaded only once */
  name: string
  download: () => Promise<Module>
  children: (code: Module) => ReactNode
  /** Shown during the download */
  waiting?: ReactNode
  /** Said when the download fails */
  failedTitle?: string
  failedText?: string
}

/**
 * A part of a page that is not always needed, such as a form behind a button: its code is
 * downloaded when it appears, not with the page (ATC-104). When that fails, the page around it
 * stays, and the user can try again.
 */
export function LazyPart<Module>({
  name,
  download,
  children,
  waiting,
  failedTitle,
  failedText,
}: Readonly<LazyPartProps<Module>>) {
  const { t } = useTranslation()
  const code = useQuery({
    queryKey: ['code', name],
    queryFn: download,
    staleTime: Infinity,
    retry: false,
    // Without internet it must fail and say so, not wait
    networkMode: 'always',
    structuralSharing: false,
  })

  if (code.data) return children(code.data)
  if (code.isFetching) return waiting ?? <p role="status">{t('access.checking')}</p>
  return (
    <Alert title={failedTitle}>
      <p>{failedText ?? t('error.partNotDownloaded')}</p>
      <Button variant="secondary" onClick={() => void code.refetch()}>
        {t('access.tryAgain')}
      </Button>
    </Alert>
  )
}
