import { useMemo, useState, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Card, EmptyState, Tile } from '../../../components/ui'
import { nameIn, sortByName, type TranslatedNames } from '../../../lib/names'
import { useRenameListItem, useSetActive } from '../api/mutations'
import { useAdminDistricts, useAdminUnits, type District, type Unit } from '../api/queries'
import { listNamesSchema } from '../schemas/masterListSchemas'
import { ListRow } from './ListRow'
import { ActionError, ListState } from './ListState'
import styles from './MasterLists.module.css'
import { NamesForm } from './NamesForm'

type Row = TranslatedNames & { id?: number; active?: boolean }

type FixedListProps<T extends Row> = {
  kind: 'districts' | 'units'
  query: { data: T[] | undefined; isPending: boolean; isError: boolean }
  details: (row: T) => ReactNode
}

/**
 * Districts and units have fixed rows (fixed ids and codes that other data points to), so the
 * administrator can only change their names or deactivate and activate them.
 */
function FixedList<T extends Row>({ kind, query, details }: FixedListProps<T>) {
  const { t, i18n } = useTranslation('admin')
  const rename = useRenameListItem(kind)
  const setActive = useSetActive(kind)
  const schema = useMemo(() => listNamesSchema(t), [t])
  const [editingId, setEditingId] = useState<number | null>(null)

  return (
    <Card title={t(`${kind}.title`)}>
      <p className={styles.note}>{t(`${kind}.note`)}</p>
      <ActionError show={setActive.isError} />
      <ListState query={query} empty={<EmptyState title={t('masterLists.loadError')} />}>
        {(rows) => (
          <div className={styles.list}>
            {sortByName(rows, i18n.language).map((row) => {
              const id = row.id
              if (id === undefined) {
                return null
              }
              return id === editingId ? (
                <Tile key={id}>
                  <NamesForm
                    title={t('form.renameTitle', { name: nameIn(row, i18n.language) })}
                    schema={schema}
                    defaultValues={{
                      nameEn: row.nameEn ?? '',
                      nameSi: row.nameSi ?? '',
                      nameTa: row.nameTa ?? '',
                    }}
                    takenMessage={t('form.errors.nameTaken')}
                    onSave={async (names) => {
                      await rename.mutateAsync({
                        id,
                        body: {
                          nameEn: names.nameEn,
                          nameSi: names.nameSi ?? '',
                          nameTa: names.nameTa,
                        },
                      })
                      setEditingId(null)
                    }}
                    onCancel={() => setEditingId(null)}
                  />
                </Tile>
              ) : (
                <ListRow
                  key={id}
                  item={row}
                  details={details(row)}
                  onEdit={() => setEditingId(id)}
                  onToggleActive={() => setActive.mutate({ id, active: row.active === false })}
                  toggling={setActive.isPending && setActive.variables?.id === id}
                />
              )
            })}
          </div>
        )}
      </ListState>
    </Card>
  )
}

export function DistrictList() {
  const districts = useAdminDistricts()
  return (
    <FixedList<District>
      kind="districts"
      query={districts}
      details={(district) => <span>{district.province}</span>}
    />
  )
}

export function UnitList() {
  const { t } = useTranslation('admin')
  const units = useAdminUnits()
  const kindName = (kind: string | undefined) =>
    kind === 'AREA' || kind === 'WEIGHT' || kind === 'VOLUME' || kind === 'COUNT'
      ? t(`units.kinds.${kind}`)
      : kind
  return (
    <FixedList<Unit>
      kind="units"
      query={units}
      details={(unit) => (
        <>
          <span>{t('units.code', { code: unit.code })}</span>
          <span>{kindName(unit.kind)}</span>
        </>
      )}
    />
  )
}
