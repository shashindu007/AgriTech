import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Alert, Button, Card, Input, Select } from '../../../components/ui'
import { useSaveStockAndPrice, type Product } from '../api/products'
import { productProblem } from '../api/productProblem'
import {
  packagesOf,
  STOCK_STATUSES,
  stockPriceSchema,
  type StockPriceErrorKey,
  type StockPriceValues,
} from '../schemas/stockPriceSchema'
import styles from './Products.module.css'

type StockPriceFormProps = {
  product: Product
  onSaved: () => void
  onCancel: () => void
}

/** Changes only the price and stock of a product, without a new review when it is approved (ATC-079). */
export function StockPriceForm({ product, onSaved, onCancel }: Readonly<StockPriceFormProps>) {
  const { t } = useTranslation('products')
  // The version the dealer opened: the list may load again while the form is open
  const [version] = useState(product.version ?? 0)
  const save = useSaveStockAndPrice(product.id ?? 0)
  const {
    register,
    handleSubmit,
    control,
    formState: { errors },
  } = useForm<StockPriceValues>({
    resolver: zodResolver(stockPriceSchema),
    defaultValues: {
      priceLkr: String(product.priceLkr ?? ''),
      stockStatus: product.stockStatus ?? 'IN_STOCK',
      stockQty: product.stockQty ? String(product.stockQty) : '',
    },
  })
  const outOfStock = useWatch({ control, name: 'stockStatus' }) === 'OUT'

  const field = (name: keyof StockPriceValues) => {
    const key = errors[name]?.message
    return { error: key ? t(`errors.${key as StockPriceErrorKey}`) : undefined, ...register(name) }
  }

  const onSubmit = handleSubmit((values) =>
    save.mutate(
      {
        priceLkr: Number(values.priceLkr),
        stockStatus: values.stockStatus,
        stockQty: packagesOf(values),
        version,
      },
      { onSuccess: onSaved },
    ),
  )

  return (
    <Card title={t('stockPrice.title', { name: product.name })} className={styles.card}>
      <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
        <p className={styles.text}>
          {t(product.status === 'ACTIVE' ? 'stockPrice.intro' : 'stockPrice.introWaiting')}
        </p>
        <div className={styles.fields}>
          <Input
            inputMode="decimal"
            autoComplete="off"
            label={t('form.price')}
            {...field('priceLkr')}
          />
          <Select label={t('form.stockStatus')} {...field('stockStatus')}>
            {STOCK_STATUSES.map((status) => (
              <option key={status} value={status}>
                {t(`stock.${status}`)}
              </option>
            ))}
          </Select>
          {!outOfStock && (
            <Input
              inputMode="numeric"
              autoComplete="off"
              label={t('form.stockQty')}
              {...field('stockQty')}
            />
          )}
        </div>
        {outOfStock && product.status === 'ACTIVE' && (
          <p className={styles.text}>{t('stockPrice.out')}</p>
        )}
        {save.isError && <Alert tone="error">{t(`problem.${productProblem(save.error)}`)}</Alert>}
        <div className={styles.buttons}>
          <Button type="submit" disabled={save.isPending}>
            {t(save.isPending ? 'form.saving' : 'stockPrice.save')}
          </Button>
          <Button variant="secondary" onClick={onCancel} disabled={save.isPending}>
            {t('form.cancel')}
          </Button>
        </div>
      </form>
    </Card>
  )
}
