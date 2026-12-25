// From the texts of a form to what the server takes. An empty optional field is left out.
import type { components } from '../../../api/generated/schema'
import type { ProfileFieldName } from '../schemas/registerSchema'

type Values = Record<ProfileFieldName, string>
type Schemas = components['schemas']

const optional = (text: string) => text.trim() || undefined

export const buyerDetails = (values: Values): Schemas['BuyerDetails'] => ({
  businessName: optional(values.businessName),
  districtId: Number(values.districtId),
  phone: optional(values.phone),
})

export const dealerDetails = (values: Values): Schemas['DealerDetails'] => ({
  businessName: values.businessName.trim(),
  registrationNumber: values.registrationNumber.trim(),
  districtId: Number(values.districtId),
  phone: optional(values.phone),
})

export const officerDetails = (values: Values): Schemas['OfficerDetails'] => ({
  officerNumber: values.officerNumber.trim(),
  districtId: Number(values.districtId),
  serviceArea: optional(values.serviceArea),
  phone: optional(values.phone),
})
