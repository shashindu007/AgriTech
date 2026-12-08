import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Badge, Button, Tile } from '../../../components/ui'
import { nameIn, type TranslatedNames } from '../../../lib/names'
import styles from './ListRow.module.css'

type Item = TranslatedNames & { active?: boolean }

type ListRowProps = {
  item: Item
  /** Small facts under the names, for example the category or the unit code */
  details?: ReactNode
  /** Buttons such as "Varieties", shown before Edit and Deactivate */
  extraActions?: ReactNode
  onEdit: () => void
  onToggleActive: () => void
  /** True while this row's activate/deactivate is being saved */
  toggling?: boolean
}

/**
 * One row of a master list: the name in the screen's language, all three names under it (so the
 * administrator can check the translations), an "Inactive" badge and the row's buttons.
 */
export function ListRow({
  item,
  details,
  extraActions,
  onEdit,
  onToggleActive,
  toggling = false,
}: ListRowProps) {
  const { t, i18n } = useTranslation('admin')
  const name = nameIn(item, i18n.language)
  const active = item.active !== false

  return (
    <Tile className={styles.row}>
      <div className={styles.head}>
        <p className={styles.name}>{name}</p>
        {!active && <Badge tone="neutral">{t('masterLists.inactive')}</Badge>}
      </div>
      <p className={styles.names}>
        <span>{item.nameEn}</span>
        {' · '}
        <span lang="si">{item.nameSi || '–'}</span>
        {' · '}
        {item.nameTa ? (
          <span lang="ta">{item.nameTa}</span>
        ) : (
          <span>{t('masterLists.noTamil')}</span>
        )}
      </p>
      {details && <div className={styles.details}>{details}</div>}
      <div className={styles.actions}>
        {extraActions}
        <Button
          variant="secondary"
          onClick={onEdit}
          aria-label={`${t('masterLists.edit')}: ${name}`}
        >
          {t('masterLists.edit')}
        </Button>
        <Button
          variant="secondary"
          onClick={onToggleActive}
          disabled={toggling}
          aria-label={`${active ? t('masterLists.deactivate') : t('masterLists.activate')}: ${name}`}
        >
          {active ? t('masterLists.deactivate') : t('masterLists.activate')}
        </Button>
      </div>
    </Tile>
  )
}
