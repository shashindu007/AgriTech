import { useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Button, Card, EmptyState, Tile } from '../../../components/ui'
import { nameIn, sortByName } from '../../../lib/names'
import { useSaveVariety, useSetActive } from '../api/mutations'
import { useAdminVarieties, type Crop } from '../api/queries'
import { varietySchema } from '../schemas/masterListSchemas'
import styles from './MasterLists.module.css'
import { ListRow } from './ListRow'
import { ActionError, ListState } from './ListState'
import { NamesForm } from './NamesForm'

/** The varieties of one crop, opened from the crop's row. */
export function VarietyPanel({ crop }: { crop: Crop & { id: number } }) {
  const { t, i18n } = useTranslation('admin')
  const varieties = useAdminVarieties(crop.id)
  const save = useSaveVariety(crop.id)
  const setActive = useSetActive('varieties')
  const schema = useMemo(() => varietySchema(t), [t])
  const [adding, setAdding] = useState(false)
  const [editingId, setEditingId] = useState<number | null>(null)
  const cropName = nameIn(crop, i18n.language)

  return (
    <Card
      title={t('varieties.title', { crop: cropName })}
      action={
        !adding && (
          <Button variant="secondary" withIcon onClick={() => setAdding(true)}>
            {t('varieties.add')}
          </Button>
        )
      }
    >
      {adding && (
        <Tile>
          <NamesForm
            title={t('form.addVarietyTitle')}
            schema={schema}
            sinhalaOptional
            takenMessage={t('form.errors.varietyTaken')}
            onSave={async (body) => {
              await save.mutateAsync({ body })
              setAdding(false)
            }}
            onCancel={() => setAdding(false)}
          />
        </Tile>
      )}
      <ActionError show={setActive.isError} />
      <ListState query={varieties} empty={<EmptyState title={t('varieties.empty')} />}>
        {(rows) => (
          <div className={styles.list}>
            {sortByName(rows, i18n.language).map((variety) =>
              variety.id === editingId ? (
                <Tile key={variety.id}>
                  <NamesForm
                    title={t('form.editTitle', { name: nameIn(variety, i18n.language) })}
                    schema={schema}
                    sinhalaOptional
                    defaultValues={{
                      nameEn: variety.nameEn ?? '',
                      nameSi: variety.nameSi ?? '',
                      nameTa: variety.nameTa ?? '',
                    }}
                    takenMessage={t('form.errors.varietyTaken')}
                    onSave={async (body) => {
                      await save.mutateAsync({ id: variety.id, body })
                      setEditingId(null)
                    }}
                    onCancel={() => setEditingId(null)}
                  />
                </Tile>
              ) : (
                <ListRow
                  key={variety.id}
                  item={variety}
                  onEdit={() => setEditingId(variety.id ?? null)}
                  onToggleActive={() =>
                    variety.id !== undefined &&
                    setActive.mutate({ id: variety.id, active: variety.active === false })
                  }
                  toggling={setActive.isPending && setActive.variables?.id === variety.id}
                />
              ),
            )}
          </div>
        )}
      </ListState>
    </Card>
  )
}
