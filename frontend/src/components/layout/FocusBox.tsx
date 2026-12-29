import { useEffect, useRef, type HTMLAttributes } from 'react'

type FocusBoxProps = HTMLAttributes<HTMLDivElement> & {
  /** What the box shows now, for example 'form' or 'card'. The box looks at the focus when it changes. */
  shown: string | number | boolean
}

/**
 * A part of a page that changes in place: a button opens a form, and saving closes it again. The
 * button that was used is gone then, and the focus with it, so somebody without a mouse would start
 * again at the top of the page. This box takes the focus (ATC-105), but never from a field or button
 * that has it.
 */
export function FocusBox({ shown, children, ...props }: Readonly<FocusBoxProps>) {
  const box = useRef<HTMLDivElement>(null)
  const before = useRef(shown)

  useEffect(() => {
    if (before.current === shown) return
    before.current = shown
    if (document.activeElement === document.body) box.current?.focus()
  }, [shown])

  return (
    <div ref={box} tabIndex={-1} {...props}>
      {children}
    </div>
  )
}
