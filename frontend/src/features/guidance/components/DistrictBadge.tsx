import { useTranslation } from 'react-i18next'
import { Badge } from '../../../components/ui'
import { districtName, DISTRICTS_SHOWN, type GuidanceDistrict } from './districts'
import styles from './DistrictBadge.module.css'

type DistrictBadgeProps = {
  districts: GuidanceDistrict[] | undefined
  /** Every name, for the article page; a tile shows the first few and "+2 more" */
  showAll?: boolean
}

/**
 * The districts an article is meant for (ATC-043), as "Area: Kandy, Matale". Nothing is shown
 * when it is not tagged for an area: the app never claims advice is for an area unless it is
 * tagged that way.
 */
export function DistrictBadge({ districts, showAll = false }: Readonly<DistrictBadgeProps>) {
  const { t, i18n } = useTranslation('guidance')
  if (!districts?.length) {
    return null
  }
  const shown = showAll ? districts : districts.slice(0, DISTRICTS_SHOWN)
  const names = shown.map((district) => districtName(district, i18n.language)).join(', ')
  const more = districts.length - shown.length
  return (
    <Badge>
      <span className={showAll ? styles.all : undefined}>
        {t('list.districts', { names })}
        {more > 0 && ` ${t('list.moreDistricts', { count: more })}`}
      </span>
    </Badge>
  )
}
