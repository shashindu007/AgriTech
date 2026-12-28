import { useEffect, useRef } from 'react'
import { useLocation } from 'react-router'

/**
 * Moves the focus to the page when another page opens (ATC-102). The router changes only the
 * content, so without this a screen reader says nothing and Tab goes on from the old place.
 * Filters and page numbers in the address are not another page. The place on the screen stays:
 * pages scroll themselves. A page that already put the focus somewhere keeps it there.
 */
export function useFocusOnPageChange(mainId: string) {
  const { pathname } = useLocation()
  const shown = useRef(pathname)
  useEffect(() => {
    if (shown.current === pathname) return
    shown.current = pathname
    const main = document.getElementById(mainId)
    if (!main?.contains(document.activeElement)) main?.focus({ preventScroll: true })
  }, [pathname, mainId])
}
