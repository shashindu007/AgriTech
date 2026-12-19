import { Fragment, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Badge, Button, Card, EmptyState, Tile } from '../../../components/ui'
import { nameIn, sortByName } from '../../../lib/names'
import { useSaveCrop, useSetActive } from '../api/mutations'
import { useAdminCrops, useAdminUnits } from '../api/queries'
import { CropForm } from './CropForm'
import { ListRow } from './ListRow'
import { ActionError, ListState } from './ListState'
import styles from './MasterLists.module.css'
import { VarietyPanel } from './VarietyPanel'

/** The crop list: add, change, deactivate or activate a crop, and open its varieties. */
export function CropList() {
  const { t, i18n } = useTranslation('admin')
  const crops = useAdminCrops()
  // All units, also deactivated ones, so an old default unit still shows its name
  const units = useAdminUnits()
  const save = useSaveCrop()
  const setActive = useSetActive('crops')
  const [adding, setAdding] = useState(false)
  const [editingId, setEditingId] = useState<number | null>(null)
  const [openId, setOpenId] = useState<number | null>(null)

  const unitName = (unitId: number | undefined) =>
    nameIn(
      units.data?.find((unit) => unit.id === unitId),
      i18n.language,
    )

  return (
    <Card
      title={t('crops.title')}
      action={
        !adding && (
          <Button variant="secondary" withIcon onClick={() => setAdding(true)}>
            {t('crops.add')}
          </Button>
        )
      }
    >
      {adding && (
        <Tile>
          <CropForm
            title={t('form.addCropTitle')}
            onSave={async (body) => {
              await save.mutateAsync({ body })
              setAdding(false)
            }}
            onCancel={() => setAdding(false)}
          />
        </Tile>
      )}
      <ActionError show={setActive.isError} />
      <ListState
        query={crops}
        empty={<EmptyState title={t('crops.empty')} text={t('crops.emptyText')} />}
      >
        {(rows) => (
          <div className={styles.list}>
            {sortByName(rows, i18n.language).map((crop) => {
              const id = crop.id
              if (id === undefined) {
                return null
              }
              if (id === editingId) {
                return (
                  <Tile key={id}>
                    <CropForm
                      title={t('form.editTitle', { name: nameIn(crop, i18n.language) })}
                      crop={crop}
                      onSave={async (body) => {
                        await save.mutateAsync({ id, body })
                        setEditingId(null)
                      }}
                      onCancel={() => setEditingId(null)}
                    />
                  </Tile>
                )
              }
              const open = openId === id
              return (
                <Fragment key={id}>
                  <ListRow
                    item={crop}
                    details={
                      <>
                        {crop.category && (
                          <Badge tone="green">{t(`categories.${crop.category}`)}</Badge>
                        )}
                        <span>
                          {t('crops.defaultUnit')}:{' '}
                          {crop.defaultUnitId == null
                            ? t('crops.noUnit')
                            : unitName(crop.defaultUnitId)}
                        </span>
                      </>
                    }
                    extraActions={
                      <Button
                        variant="secondary"
                        aria-expanded={open}
                        aria-label={`${open ? t('crops.hideVarieties') : t('crops.showVarieties')}: ${nameIn(crop, i18n.language)}`}
                        onClick={() => setOpenId(open ? null : id)}
                      >
                        {open ? t('crops.hideVarieties') : t('crops.showVarieties')}
                      </Button>
                    }
                    onEdit={() => setEditingId(id)}
                    onToggleActive={() => setActive.mutate({ id, active: crop.active === false })}
                    toggling={setActive.isPending && setActive.variables?.id === id}
                  />
                  {open && <VarietyPanel crop={{ ...crop, id }} />}
                </Fragment>
              )
            })}
          </div>
        )}
      </ListState>
    </Card>
  )
}
