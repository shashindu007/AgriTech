import { useEffect } from 'react'
import { useTranslation } from 'react-i18next'
import { useLocation } from 'react-router'
import { Card, PageHeader, Tile } from '../../../components/ui'
import { REPORT_SECTION_ID } from '../terms'
import styles from './MarketplaceTermsPage.module.css'

/** Each section of the terms: its title key and the keys of its points, in the order shown. */
const sections = [
  {
    title: 'terms.offers.title',
    points: ['terms.offers.proposal', 'terms.offers.notAuction', 'terms.offers.choice'],
  },
  {
    title: 'terms.platform.title',
    points: ['terms.platform.delivery', 'terms.platform.payment', 'terms.platform.arrange'],
  },
  {
    title: 'terms.accepting.title',
    points: ['terms.accepting.confirm', 'terms.accepting.order', 'terms.accepting.expiry'],
  },
  { title: 'terms.prices.title', points: ['terms.prices.reference'] },
  { title: 'terms.privacy.title', points: ['terms.privacy.hidden'] },
] as const

const reportSteps = [
  'terms.report.talk',
  'terms.report.reportUser',
  'terms.report.reportOrder',
  'terms.report.review',
] as const

/**
 * Marketplace terms (ATC-068). Shown in full here, and in short by MarketplaceTermsNotice
 * before a first offer is sent (ATC-063) and before an offer is accepted (ATC-066).
 */
export function MarketplaceTermsPage() {
  const { t } = useTranslation('marketplace')
  const { hash } = useLocation()

  // A link to /market/terms#report opens the page at the report section. The browser does
  // this on a full page load, but not when the router changes the page, so do it here.
  useEffect(() => {
    if (hash === `#${REPORT_SECTION_ID}`) {
      document.getElementById(REPORT_SECTION_ID)?.scrollIntoView()
    }
  }, [hash])

  return (
    <div className={styles.page}>
      <PageHeader title={t('terms.title')} subtitle={t('terms.intro')} />
      {sections.map((section) => (
        <Card key={section.title} title={t(section.title)}>
          <ul className={styles.points}>
            {section.points.map((point) => (
              <li key={point}>
                <Tile>{t(point)}</Tile>
              </li>
            ))}
          </ul>
        </Card>
      ))}
      <Card id={REPORT_SECTION_ID} title={t('terms.report.title')} className={styles.report}>
        <p>{t('terms.report.intro')}</p>
        <ol className={styles.points}>
          {reportSteps.map((step) => (
            <li key={step}>
              <Tile>{t(step)}</Tile>
            </li>
          ))}
        </ol>
      </Card>
    </div>
  )
}
