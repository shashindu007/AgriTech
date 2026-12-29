import { act } from '@testing-library/react'

/** What the browser says when the user comes back to the website: old data is loaded again. */
export function comeBack() {
  act(() => {
    window.dispatchEvent(new Event('visibilitychange'))
  })
}
