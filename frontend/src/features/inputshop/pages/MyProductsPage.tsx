import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { FocusBox } from '../../../components/layout/FocusBox'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button, EmptyState, PageHeader } from '../../../components/ui'
import { isNoAccess } from '../../../lib/queryProblems'
import { useMyProducts } from '../api/products'
import { ProductCard } from '../components/ProductCard'
import { ProductForm } from '../components/ProductForm'
import { StockPriceForm } from '../components/StockPriceForm'
import styles from '../components/Products.module.css'

/**
 * My products (ATC-078, ATC-079): what the signed-in dealer sells. The server shows each dealer only their own
 * and checks this on every request. Only one form is open at a time.
 */
export function MyProductsPage() {
  const { t } = useTranslation('products')
  const products = useMyProducts()
  const [editing, setEditing] = useState<number | 'new'>()
  const [onlyStockAndPrice, setOnlyStockAndPrice] = useState(false)
  const [justSaved, setJustSaved] = useState(false)

  const noAccess = isNoAccess(products.error)
  const open = (what: number | 'new', stockAndPrice = false) => {
    setOnlyStockAndPrice(stockAndPrice)
    setJustSaved(false)
    setEditing(what)
  }
  const close = () => setEditing(undefined)
  const saved = () => {
    setJustSaved(true)
    close()
  }

  const EditForm = onlyStockAndPrice ? StockPriceForm : ProductForm
  const addButton = (
    <Button withIcon onClick={() => open('new')}>
      {t('page.add')}
    </Button>
  )

  const content = () => {
    if (noAccess) {
      return (
        <Alert tone="error" title={t('page.noAccessTitle')}>
          {t('page.noAccessText')}
        </Alert>
      )
    }
    // When only a reload fails, the products and an open form stay: nobody loses what they typed
    if (products.isError && !products.data) {
      return (
        <Alert tone="error" title={t('page.loadErrorTitle')}>
          <p>{t('page.loadErrorText')}</p>
          <Button variant="secondary" onClick={() => void products.refetch()}>
            {t('page.retry')}
          </Button>
        </Alert>
      )
    }
    if (!products.data) return <p role="status">{t('page.loading')}</p>
    if (products.data.length === 0 && editing !== 'new') {
      return (
        <EmptyState title={t('page.emptyTitle')} text={t('page.emptyText')} action={addButton} />
      )
    }
    return (
      <div className={styles.products}>
        {editing === 'new' && <ProductForm onSaved={saved} onCancel={close} />}
        {products.data.map((product) => (
          <FocusBox key={product.id} shown={editing === product.id}>
            {editing === product.id ? (
              <EditForm product={product} onSaved={saved} onCancel={close} />
            ) : (
              <ProductCard
                product={product}
                onEdit={() => open(product.id ?? 0)}
                onStockAndPrice={() => open(product.id ?? 0, true)}
              />
            )}
          </FocusBox>
        ))}
      </div>
    )
  }

  const showButton = !noAccess && (products.data?.length ?? 0) > 0 && editing !== 'new'
  return (
    <div className={styles.page}>
      <PageHeader
        title={t('page.title')}
        subtitle={t('page.intro')}
        actions={showButton ? addButton : undefined}
      />
      <OldDataNotice queries={[products]} />
      {justSaved && <Alert tone="success">{t('page.saved')}</Alert>}
      {content()}
    </div>
  )
}
