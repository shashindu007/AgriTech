import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { FileUpload } from '../../../components/files'
import { UnitSelect, useActiveUnits } from '../../../components/form'
import { Alert, Button, Card, Input, Select, Textarea } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import { useProductCategories, useSaveProduct, type Product } from '../api/products'
import {
  MAX_BRAND,
  MAX_DESCRIPTION,
  MAX_NAME,
  productSchema,
  STOCK_STATUSES,
  type ProductErrorKey,
  type ProductFormValues,
} from '../schemas/productSchema'
import styles from './Products.module.css'

type ProductFormProps = {
  /** The product to change; left out for a new one */
  product?: Product
  onSaved: () => void
  onCancel: () => void
}

/** What a failed save means for the dealer: a key in products.json (problem.*). */
function problemKey(error: unknown) {
  if (error instanceof ApiError) {
    if (error.status === 400) return 'checkFields'
    if (error.status === 403) return 'notVerified'
    if (error.status === 404) return 'notFound'
    if (error.status === 409) return 'changed'
  }
  return 'saveFailed'
}

/** The form for a new or a changed product, in its card (ATC-078). */
export function ProductForm({ product, onSaved, onCancel }: Readonly<ProductFormProps>) {
  const { t, i18n } = useTranslation('products')
  // The version the dealer opened. The list may load again while the form is open, and a newer
  // version must not hide that somebody else changed the product.
  const [version] = useState(product?.version ?? null)
  const [photoIds, setPhotoIds] = useState(product?.photoIds ?? [])
  const [uploading, setUploading] = useState(false)
  const categories = useProductCategories()
  const units = useActiveUnits()
  const countUnits = (units.data ?? [])
    .filter((unit) => unit.kind === 'COUNT')
    .map((unit) => String(unit.id))
  const save = useSaveProduct(product?.id)
  const {
    register,
    handleSubmit,
    control,
    formState: { errors },
  } = useForm<ProductFormValues>({
    resolver: zodResolver(productSchema(countUnits)),
    defaultValues: {
      categoryId: String(product?.categoryId ?? ''),
      name: product?.name ?? '',
      brand: product?.brand ?? '',
      description: product?.description ?? '',
      packageSize: String(product?.packageSize ?? ''),
      packageUnitId: String(product?.packageUnitId ?? ''),
      priceLkr: String(product?.priceLkr ?? ''),
      stockStatus: product?.stockStatus ?? 'IN_STOCK',
      stockQty: product?.stockQty ? String(product.stockQty) : '',
    },
  })
  const outOfStock = useWatch({ control, name: 'stockStatus' }) === 'OUT'

  // A drop-down can show the saved choice only when its list is there
  const listsFailed = (categories.isError && !categories.data) || (units.isError && !units.data)
  const listsReady = categories.data && units.data

  const field = (name: keyof ProductFormValues) => {
    const key = errors[name]?.message
    return { error: key ? t(`errors.${key as ProductErrorKey}`) : undefined, ...register(name) }
  }

  const onSubmit = handleSubmit((values) =>
    save.mutate(
      {
        categoryId: Number(values.categoryId),
        name: values.name,
        brand: values.brand || null,
        description: values.description,
        packageSize: Number(values.packageSize),
        packageUnitId: Number(values.packageUnitId),
        priceLkr: Number(values.priceLkr),
        stockStatus: values.stockStatus,
        stockQty: values.stockStatus === 'OUT' ? 0 : Number(values.stockQty),
        photoIds,
        version,
      },
      { onSuccess: onSaved },
    ),
  )

  const cancel = (
    <Button variant="secondary" onClick={onCancel} disabled={save.isPending}>
      {t('form.cancel')}
    </Button>
  )

  const content = () => {
    if (listsFailed) {
      return (
        <>
          <Alert tone="error">{t('form.listsError')}</Alert>
          <div className={styles.buttons}>
            <Button
              variant="secondary"
              onClick={() => void Promise.all([categories.refetch(), units.refetch()])}
            >
              {t('page.retry')}
            </Button>
            {cancel}
          </div>
        </>
      )
    }
    if (!listsReady) return <p role="status">{t('form.loading')}</p>
    return (
      <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
        <p className={styles.text}>
          {t(product?.status === 'ACTIVE' ? 'form.reviewAgain' : 'form.review')}
        </p>
        <div className={styles.fields}>
          <Select label={t('form.category')} {...field('categoryId')}>
            <option value="">{t('form.choose')}</option>
            {categories.data.map((category) => (
              <option key={category.id} value={category.id}>
                {nameIn(category.name, i18n.language)}
              </option>
            ))}
          </Select>
          <Input label={t('form.name')} maxLength={MAX_NAME} {...field('name')} />
          <Input label={t('form.brand')} maxLength={MAX_BRAND} {...field('brand')} />
          <Input
            inputMode="decimal"
            autoComplete="off"
            label={t('form.packageSize')}
            hint={t('form.packageSizeHint')}
            {...field('packageSize')}
          />
          <UnitSelect
            label={t('form.packageUnit')}
            kind={['WEIGHT', 'VOLUME', 'COUNT']}
            saved={product && { id: product.packageUnitId, ...product.packageUnit }}
            {...field('packageUnitId')}
          />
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
          <Textarea
            className={styles.wide}
            rows={5}
            maxLength={MAX_DESCRIPTION}
            label={t('form.description')}
            hint={t('form.descriptionHint')}
            {...field('description')}
          />
        </div>
        <FileUpload
          label={t('form.photos')}
          purpose="PRODUCT_PHOTO"
          value={photoIds}
          onChange={setPhotoIds}
          onUploadingChange={setUploading}
          max={3}
        />
        {save.isError && <Alert tone="error">{t(`problem.${problemKey(save.error)}`)}</Alert>}
        <div className={styles.buttons}>
          <Button type="submit" disabled={save.isPending || uploading}>
            {t(save.isPending ? 'form.saving' : 'form.save')}
          </Button>
          {cancel}
        </div>
      </form>
    )
  }

  return (
    <Card title={t(product ? 'form.editTitle' : 'form.newTitle')} className={styles.card}>
      {content()}
    </Card>
  )
}
