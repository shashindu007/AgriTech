import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Card, Tile } from '../../../components/ui'
import { REPORT_SECTION_ID, TERMS_PATH } from '../terms'
import styles from './MarketplaceTermsNotice.module.css'

/**
 * The marketplace terms in short, with links to the full terms and to the report section
 * (ATC-068). Show it before a buyer sends their first offer (ATC-063) and before a farmer
 * accepts an offer (ATC-066). The screen that shows it asks the user to confirm. The links open in a
 * new tab, so a form that is half filled in stays as it is.
 */
export function MarketplaceTermsNotice() {
  const { t } = useTranslation('marketplace')

  return (
    <Card tone="tint" title={t('notice.title')}>
      <ul className={styles.points}>
        <li>
          <Tile className={styles.tile}>{t('notice.offer')}</Tile>
        </li>
        <li>
          <Tile className={styles.tile}>{t('notice.platform')}</Tile>
        </li>
      </ul>
      <div className={styles.links}>
        <Link to={TERMS_PATH} target="_blank" rel="noreferrer">
          {t('notice.readFull')}
        </Link>
        <Link to={`${TERMS_PATH}#${REPORT_SECTION_ID}`} target="_blank" rel="noreferrer">
          {t('notice.report')}
        </Link>
      </div>
    </Card>
  )
}
