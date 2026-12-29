import { useTranslation } from 'react-i18next'
import { useParams } from 'react-router'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button, EmptyState, PageHeader } from '../../../components/ui'
import { useDealerShop } from '../api/shop'
import styles from '../components/Shop.module.css'
import { ShopCard } from '../components/ShopCard'

/** One shop, as farmers see it (ATC-077). The products of a shop will lead here (ATC-079). */
export function ShopPage() {
  const { t } = useTranslation('inputshop')
  const { dealerId = '' } = useParams()
  const found = useDealerShop(dealerId)

  return (
    <div className={styles.page}>
      <PageHeader title={t('shop.title')} />
      <OldDataNotice queries={[found]} />
      {found.data?.shop && <ShopCard business={found.data.business} shop={found.data.shop} />}
      {found.data === null && (
        <EmptyState title={t('shop.notFoundTitle')} text={t('shop.notFoundText')} />
      )}
      {found.data === undefined && found.isError && (
        <Alert tone="error" title={t('shop.loadErrorTitle')}>
          <p>{t('page.loadErrorText')}</p>
          <Button variant="secondary" onClick={() => void found.refetch()}>
            {t('page.retry')}
          </Button>
        </Alert>
      )}
      {found.isPending && <p role="status">{t('shop.loading')}</p>}
    </div>
  )
}
