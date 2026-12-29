import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ArrowRightIcon } from '../../../components/ui'
import styles from './FarmLinks.module.css'

/** The other pages about the farm. Crops and their costs need a plot first. */
const PAGES = [
  { to: '/farm/crops', label: 'page.openCrops', needsPlot: true },
  { to: '/farm/calendar', label: 'page.openCalendar', needsPlot: false },
  { to: '/farm/reminders', label: 'page.openReminders', needsPlot: false },
  { to: '/farm/costs', label: 'page.openCosts', needsPlot: true },
  { to: '/farm/income', label: 'page.openIncome', needsPlot: false },
] as const

/** The way from My farm to the crops, calendar, reminders and money (ATC-105). */
export function FarmLinks({ hasPlots }: Readonly<{ hasPlots: boolean }>) {
  const { t } = useTranslation('farms')

  return (
    <nav aria-label={t('page.links')}>
      <ul className={styles.links}>
        {PAGES.filter(({ needsPlot }) => hasPlots || !needsPlot).map(({ to, label }) => (
          <li key={to}>
            <Link to={to} className={styles.link}>
              {t(label)}
              <ArrowRightIcon className={styles.arrow} />
            </Link>
          </li>
        ))}
      </ul>
    </nav>
  )
}
