import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { usePreferencesStore } from '../../stores/preferences'
import { PriceKindLabel } from './PriceKindLabel'

describe('PriceKindLabel', () => {
  it('gives each kind of price its own name', () => {
    render(
      <>
        <PriceKindLabel kind="reference" />
        <PriceKindLabel kind="asking" />
        <PriceKindLabel kind="offer" />
      </>,
    )

    expect(screen.getByText('Reference price')).toBeInTheDocument()
    expect(screen.getByText('Asking price')).toBeInTheDocument()
    expect(screen.getByText('Buyer offer')).toBeInTheDocument()
  })

  it('uses the plain information style, so the words carry the meaning', () => {
    render(<PriceKindLabel kind="reference" />)

    expect(screen.getByText('Reference price')).toHaveAttribute('data-tone', 'neutral')
  })

  it('is shown in Sinhala when the screen is in Sinhala', () => {
    usePreferencesStore.setState({ language: 'si' })
    render(<PriceKindLabel kind="reference" />)

    expect(screen.getByText('යොමු මිල')).toBeInTheDocument()
  })
})
