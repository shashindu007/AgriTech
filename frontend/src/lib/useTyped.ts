import { useState } from 'react'

/**
 * What is typed in a filter now, before it is used. It follows the page address when that changes,
 * for example with Back.
 */
export function useTyped(value: string) {
  const [typed, setTyped] = useState(value)
  const [last, setLast] = useState(value)
  if (value !== last) {
    setLast(value)
    setTyped(value)
  }
  return [typed, setTyped] as const
}
