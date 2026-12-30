import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Navigate, useSearchParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, EmptyState, PageHeader, Pager } from '../../../components/ui'
import {
  useDecideProduct,
  useWaitingProducts,
  type ProductDecision,
} from '../api/productReviewQueries'
import { ProductReviewCard } from '../components/ProductReviewCard'
import styles from '../components/Verification.module.css'

type Notice = { tone: 'success' | 'error' | 'warning'; text: string }

const searchOf = (page: number) => (page > 0 ? `?page=${page + 1}` : '')

/**
 * Administrators check the products of dealers before farmers see them (ATC-084). The page number is
 * kept in the address, so a reload stays at the same place.
 */
export function ProductReviewPage() {
  const { t } = useTranslation('admin')
  const [params, setParams] = useSearchParams()
  const pageParam = params.get('page') ?? ''
  const page = /^[1-9]\d{0,4}$/.test(pageParam) ? Number(pageParam) - 1 : 0

  const list = useWaitingProducts(page)
  const decide = useDecideProduct()
  const [notice, setNotice] = useState<Notice | null>(null)
  const items = list.data?.items ?? []
  const totalPages = list.data?.totalPages ?? 0

  const onDecide = (decision: ProductDecision, name: string) => {
    setNotice(null)
    decide.mutate(decision, {
      onSuccess: () =>
        setNotice({ tone: 'success', text: t(`products.done.${decision.action}`, { name }) }),
      onError: (error) => {
        const changed = error instanceof ApiError && [404, 409].includes(error.status)
        setNotice(
          changed
            ? { tone: 'warning', text: t('products.stale') }
            : { tone: 'error', text: t('verification.failed') },
        )
      },
    })
  }

  const results = () => {
    // The earlier answer is about another page
    if (list.isPending || list.isPlaceholderData) {
      return <p role="status">{t('products.loading')}</p>
    }
    if (list.isError) {
      return (
        <Alert tone="error">
          {t('products.loadError')}{' '}
          <Button variant="secondary" onClick={() => void list.refetch()}>
            {t('verification.tryAgain')}
          </Button>
        </Alert>
      )
    }
    // This page is gone, for example after its last product was decided: show the last one there is
    if (items.length === 0 && page > 0) {
      const lastPage = Math.max(Math.min(totalPages, page) - 1, 0)
      return <Navigate replace to={{ search: searchOf(lastPage) }} />
    }
    if (items.length === 0) return <EmptyState title={t('products.empty')} />

    return (
      <>
        <ul className={styles.list} aria-label={t('products.list')}>
          {items.map((item) => (
            // A changed product is a new card, so an open question about the old one closes
            <li key={`${item.product?.id}-${item.product?.version}`}>
              <ProductReviewCard
                item={item}
                saving={decide.isPending}
                onDecide={(decision) => onDecide(decision, item.product?.name ?? '')}
              />
            </li>
          ))}
        </ul>
        <Pager
          page={page}
          totalPages={totalPages}
          onChange={(next) => {
            setParams(searchOf(next))
            window.scrollTo({ top: 0 })
          }}
          labels={{
            nav: t('products.pages'),
            previous: t('dataStatus.pager.previous'),
            next: t('dataStatus.pager.next'),
            status: t('dataStatus.pager.status', { page: page + 1, total: totalPages }),
          }}
        />
      </>
    )
  }

  return (
    <div className={styles.page}>
      <PageHeader title={t('products.title')} subtitle={t('products.intro')} />
      {notice && <Alert tone={notice.tone}>{notice.text}</Alert>}
      {results()}
    </div>
  )
}
