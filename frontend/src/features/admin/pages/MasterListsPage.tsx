import { useTranslation } from 'react-i18next'
import { useSearchParams } from 'react-router'
import { Chip, PageHeader } from '../../../components/ui'
import { CropList } from '../components/CropList'
import { DistrictList, UnitList } from '../components/FixedList'
import styles from './MasterListsPage.module.css'

const LISTS = ['crops', 'districts', 'units'] as const
type ListName = (typeof LISTS)[number]

function isListName(value: string | null): value is ListName {
  return LISTS.includes(value as ListName)
}

/**
 * The administrator's list manager (ATC-098): crops and their varieties, districts and units.
 * The chosen list is kept in the address (?list=units), so a reload or a shared link opens it.
 * Only administrators get answers from the server; everyone else sees the load error.
 */
export function MasterListsPage() {
  const { t } = useTranslation('admin')
  const [params, setParams] = useSearchParams()
  const chosen = params.get('list')
  const list: ListName = isListName(chosen) ? chosen : 'crops'

  return (
    <div className={styles.page}>
      <PageHeader title={t('masterLists.title')} subtitle={t('masterLists.intro')} />
      <div className={styles.tabs} role="group" aria-label={t('masterLists.tabs.label')}>
        {LISTS.map((name) => (
          <Chip
            key={name}
            selected={name === list}
            onClick={() => setParams(name === 'crops' ? {} : { list: name }, { replace: true })}
          >
            {t(`masterLists.tabs.${name}`)}
          </Chip>
        ))}
      </div>
      {list === 'crops' && <CropList />}
      {list === 'districts' && <DistrictList />}
      {list === 'units' && <UnitList />}
    </div>
  )
}
