import { useTranslation } from 'react-i18next'
import { Alert, Card } from '../../../components/ui'
import styles from './OfficerAdvice.module.css'

/**
 * The Department of Agriculture's free advisory line for farmers:
 * https://doa.gov.lk/naicc-services-1920-call-center
 */
const ADVISORY_LINE = '1920'

/**
 * Tells the farmer to contact an agricultural officer (ATC-044), and how: the advisory line or
 * the nearest Agrarian Service Centre. It always says that the app gives no diagnosis.
 *
 * article = above the steps of a high-risk article, so it is read before acting;
 * unsure = under the guidance list, for a problem that no article clearly answers.
 */
export function OfficerAdvice({ about }: Readonly<{ about: 'article' | 'unsure' }>) {
  const { t } = useTranslation('guidance')
  const content = (
    <>
      <p className={styles.text}>{t(`officer.${about}Text`)}</p>
      <a href={`tel:${ADVISORY_LINE}`} className={styles.call}>
        {t('officer.call', { number: ADVISORY_LINE })}
      </a>
      <p className={styles.text}>{t('officer.visit')}</p>
    </>
  )
  return about === 'article' ? (
    <Alert tone="warning" title={t('officer.articleTitle')}>
      {content}
    </Alert>
  ) : (
    <Card title={t('officer.unsureTitle')}>{content}</Card>
  )
}
