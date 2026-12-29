import { useTranslation } from 'react-i18next'
import { useNavigation } from 'react-router'
import styles from './PageLoading.module.css'

/** Shown in place of the first page while its code is downloaded (ATC-104). */
export function FirstPageLoading() {
  const { t } = useTranslation()
  return <p role="status">{t('access.checking')}</p>
}

/** Over the old page while the next one is downloaded. A fast connection never shows it. */
export function NextPageLoading() {
  const { t } = useTranslation()
  const loading = useNavigation().state === 'loading'
  return <div role="status">{loading && <p className={styles.note}>{t('access.checking')}</p>}</div>
}
