import { useEffect, useRef } from 'react'
import { Alert } from '../../../components/ui'
import offerStyles from './OfferForm.module.css'

type OrderNewsProps = {
  text: string
  /** False when nothing was saved */
  saved: boolean
}

/** What happened to a step of an order. Show it anew for every step, so it takes the focus again. */
export function OrderNews({ text, saved }: Readonly<OrderNewsProps>) {
  const box = useRef<HTMLDivElement>(null)
  // The button with the focus is gone, so the message takes it, and a screen reader reads it
  useEffect(() => box.current?.focus(), [])
  return (
    <div ref={box} className={offerStyles.news} tabIndex={-1}>
      <Alert tone={saved ? 'success' : 'warning'}>{text}</Alert>
    </div>
  )
}
