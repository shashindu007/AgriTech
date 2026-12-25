import { useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, PageHeader } from '../../../components/ui'
import type { NewPrice } from '../api/mutations'
import { usePriceFormOptions } from '../api/queries'
import { adminPriceOptions } from '../components/adminPriceOptions'
import { PriceCorrectionCard, type CorrectionTarget } from '../components/PriceCorrectionCard'
import { PriceEntryCard } from '../components/PriceEntryCard'
import { PriceUploadCard } from '../components/PriceUploadCard'
import styles from './AdminPricesPage.module.css'

/**
 * Admin page for reference prices from a verified report (ATC-051): upload a CSV file, type
 * one price, or correct a saved one. Only administrators may change prices; the server checks
 * this on every request.
 */
export function AdminPricesPage() {
  const { t, i18n } = useTranslation('prices')
  const lists = usePriceFormOptions()
  // Where the correction card looks first. A new target opens the card again (key), so its
  // filters start from the target.
  const [correction, setCorrection] = useState<{ key: number; target?: CorrectionTarget }>({
    key: 0,
  })
  const correctionCard = useRef<HTMLDivElement>(null)

  const noAccess =
    lists.error instanceof ApiError && (lists.error.status === 401 || lists.error.status === 403)
  if (noAccess) {
    return (
      <div className={styles.page}>
        <PageHeader title={t('admin.page.title')} />
        <Alert tone="error" title={t('admin.state.noAccessTitle')}>
          {t('admin.state.noAccessText')}
        </Alert>
      </div>
    )
  }

  const options = adminPriceOptions(lists.data, i18n.language, t)
  const listsUnavailable = lists.isPending || lists.isError

  /** "Already saved": open the correction at that report date, crop and market. */
  const correctSaved = (saved: NewPrice) => {
    setCorrection((current) => ({
      key: current.key + 1,
      target: {
        reportDate: saved.reportDate,
        cropId: options.crops.find((crop) => crop.value === saved.crop)?.id,
        marketId: options.markets.find((market) => market.value === saved.market)?.id,
      },
    }))
    correctionCard.current?.scrollIntoView?.({ behavior: 'smooth', block: 'start' })
  }

  return (
    <div className={styles.page}>
      <PageHeader title={t('admin.page.title')} subtitle={t('admin.page.intro')} />
      <Link to="/admin/data-status" className={styles.link}>
        {t('admin.page.status')}
      </Link>
      {lists.isError && (
        <Alert tone="error" title={t('admin.state.sendErrorTitle')}>
          {t('admin.state.listsError')}
        </Alert>
      )}
      <PriceUploadCard sources={options.sources} listsUnavailable={listsUnavailable} />
      <PriceEntryCard
        options={options}
        listsUnavailable={listsUnavailable}
        onCorrect={correctSaved}
      />
      <div ref={correctionCard}>
        <PriceCorrectionCard
          key={correction.key}
          options={options}
          listsUnavailable={listsUnavailable}
          target={correction.target}
        />
      </div>
    </div>
  )
}
