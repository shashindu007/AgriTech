import type { ComponentProps } from 'react'
import { useTranslation } from 'react-i18next'
import { Select } from '../../../components/ui'
import { nameIn, sortByName } from '../../../lib/names'
import { useRegisterFormOptions } from '../api/registration'

/** Choice of one district. The form around it shows a message when the list does not load. */
export function DistrictField(props: Readonly<Omit<ComponentProps<typeof Select>, 'children'>>) {
  const { t, i18n } = useTranslation('accounts')
  const lists = useRegisterFormOptions()
  return (
    <Select disabled={!lists.data} {...props}>
      <option value="">{t('register.choose')}</option>
      {sortByName(lists.data?.districts ?? [], i18n.language).map((district) => (
        <option key={district.id} value={district.id}>
          {nameIn(district, i18n.language)}
        </option>
      ))}
    </Select>
  )
}
