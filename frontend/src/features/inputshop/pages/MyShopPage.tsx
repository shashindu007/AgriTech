import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { FocusBox } from '../../../components/layout/FocusBox'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button, PageHeader } from '../../../components/ui'
import { useSessionStore } from '../../../stores/session'
import { useMyShop, type MyShop } from '../api/shop'
import styles from '../components/Shop.module.css'
import { ShopCard } from '../components/ShopCard'
import { ShopForm } from '../components/ShopForm'

/**
 * The dealer's own shop (ATC-077). The first time it is one form; after that the shop as farmers see
 * it, with a button to change it.
 */
export function MyShopPage() {
  const { t } = useTranslation('inputshop')
  const mine = useMyShop()

  return (
    <div className={styles.page}>
      <PageHeader title={t('page.title')} subtitle={t('page.intro')} />
      <Link to="/shop/orders" className={styles.link}>
        {t('page.openOrders')}
      </Link>
      <OldDataNotice queries={[mine]} />
      {mine.data && <Shop {...mine.data} />}
      {!mine.data && mine.isError && (
        <Alert tone="error" title={t('page.loadErrorTitle')}>
          <p>{t('page.loadErrorText')}</p>
          <Button variant="secondary" onClick={() => void mine.refetch()}>
            {t('page.retry')}
          </Button>
        </Alert>
      )}
      {mine.isPending && <p role="status">{t('page.loading')}</p>}
    </div>
  )
}

function Shop({ business, shop }: Readonly<MyShop>) {
  const { t } = useTranslation('inputshop')
  const userId = useSessionStore((state) => state.user?.id)
  const [editing, setEditing] = useState(false)
  const [justSaved, setJustSaved] = useState(false)
  const formOpen = editing || !shop

  return (
    <>
      {!business && (
        <Alert title={t('page.waitingTitle')}>
          <p>{t('page.waitingText')}</p>
          <Link to="/application" className={styles.link}>
            {t('page.openApplication')}
          </Link>
        </Alert>
      )}
      <FocusBox shown={formOpen} className={styles.shop}>
        {justSaved && !formOpen && (
          <Alert tone="success">{t(business ? 'page.saved' : 'page.savedWaiting')}</Alert>
        )}
        {formOpen ? (
          <ShopForm
            shop={shop ?? null}
            onSaved={() => {
              setJustSaved(true)
              setEditing(false)
              // The form is long: show the message at the top, not the end of the page
              window.scrollTo({ top: 0 })
            }}
            onCancel={shop ? () => setEditing(false) : undefined}
          />
        ) : (
          <ShopCard business={business ?? undefined} shop={shop}>
            <div className={styles.buttons}>
              <Button
                variant="secondary"
                onClick={() => {
                  setJustSaved(false)
                  setEditing(true)
                }}
              >
                {t('page.edit')}
              </Button>
              {business && (
                <Link to={`/shops/${String(userId)}`} className={styles.link}>
                  {t('page.publicPage')}
                </Link>
              )}
            </div>
          </ShopCard>
        )}
      </FocusBox>
      {business && <p className={styles.text}>{t('page.businessHint')}</p>}
    </>
  )
}
