import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useTranslation } from 'react-i18next'
import { describe, expect, it } from 'vitest'
import { LanguageSwitcher } from './LanguageSwitcher'

/** The switch next to some translated text, as on a real page. */
function Page() {
  const { t } = useTranslation()
  return (
    <>
      <LanguageSwitcher />
      <h1>{t('nav.home')}</h1>
    </>
  )
}

describe('LanguageSwitcher', () => {
  it('names each language in its own language', () => {
    render(<LanguageSwitcher />)

    expect(screen.getByRole('button', { name: 'සිංහල' })).toHaveAttribute('lang', 'si')
    expect(screen.getByRole('button', { name: 'English' })).toHaveAttribute('lang', 'en')
    expect(screen.queryByRole('button', { name: /tamil|தமிழ்/i })).not.toBeInTheDocument()
  })

  it('is a named group that shows the current language as pressed', () => {
    render(<LanguageSwitcher />)

    expect(screen.getByRole('group', { name: 'Language' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'English' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: 'සිංහල' })).toHaveAttribute('aria-pressed', 'false')
  })

  it('switches the page to Sinhala when tapped', async () => {
    render(<Page />)

    await userEvent.click(screen.getByRole('button', { name: 'සිංහල' }))

    expect(screen.getByRole('heading', { name: 'මුල් පිටුව' })).toBeInTheDocument()
    expect(screen.getByRole('group', { name: 'භාෂාව' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'සිංහල' })).toHaveAttribute('aria-pressed', 'true')
    expect(document.documentElement).toHaveAttribute('lang', 'si')
  })

  it('works with the keyboard only', async () => {
    const user = userEvent.setup()
    render(<Page />)

    await user.tab()
    expect(screen.getByRole('button', { name: 'සිංහල' })).toHaveFocus()
    await user.keyboard('{Enter}')
    expect(screen.getByRole('heading', { name: 'මුල් පිටුව' })).toBeInTheDocument()

    await user.tab()
    expect(screen.getByRole('button', { name: 'English' })).toHaveFocus()
    await user.keyboard(' ')
    expect(screen.getByRole('heading', { name: 'Home' })).toBeInTheDocument()
  })
})
