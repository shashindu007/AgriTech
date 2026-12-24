import { useTranslation } from 'react-i18next'
import { useActiveDistricts } from '../../../components/form'
import { nameIn } from '../../../lib/names'
import type { AudienceRole } from '../api/announcements'

/** Says in words who an announcement is for (ATC-095), for example "Farmers in Kandy, Matale". */
export function useAudience() {
  const { t, i18n } = useTranslation('announcements')
  const districts = useActiveDistricts()
  return (role: AudienceRole | null | undefined, districtIds: readonly number[] = []) => {
    const who = t(`audience.${role ?? 'ALL'}`)
    if (districtIds.length === 0) return who
    const names = districtIds.map(
      (id) =>
        nameIn(
          districts.data?.find((district) => district.id === id),
          i18n.language,
        ) || t('audience.district', { id }),
    )
    return t('audience.in', { who, districts: names.join(', ') })
  }
}
