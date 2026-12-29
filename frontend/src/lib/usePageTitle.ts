import { useEffect } from 'react'
import { useTranslation } from 'react-i18next'

/**
 * Names the browser tab after the page (ATC-102). A screen reader says this first, and it tells
 * open tabs apart. When the page closes, the name of the app is left until the next page has its
 * title. An effect and not React's <title>, which would add a second one next to index.html.
 */
export function usePageTitle(title: string) {
  const { t } = useTranslation()
  const appName = t('app.name')
  useEffect(() => {
    document.title = title ? `${title} · ${appName}` : appName
    return () => {
      document.title = appName
    }
  }, [title, appName])
}
