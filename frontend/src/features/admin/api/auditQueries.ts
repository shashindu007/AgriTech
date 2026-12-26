// Reads the audit history of every module (ATC-097). Only administrators may read it (the server
// checks); nobody can change it.
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type AuditLogEntry = components['schemas']['AuditLogEntryResponse']
export type AuditLogPage = components['schemas']['AuditLogPageResponse']
export type AuditLogFilterOptions = components['schemas']['AuditLogFilterOptionsResponse']

/** What to look for; an empty value means "any". Days are yyyy-mm-dd in Sri Lanka. */
export type AuditFilters = {
  action: string
  entity: string
  entityId: string
  actorId: string
  from: string
  to: string
}

export const NO_FILTERS: AuditFilters = {
  action: '',
  entity: '',
  entityId: '',
  actorId: '',
  from: '',
  to: '',
}

const PATH = '/api/admin/audit-logs'

/** The query string of a search, without empty filters */
export function auditQuery(filters: AuditFilters, page: number): string {
  const params = new URLSearchParams()
  Object.entries(filters).forEach(([name, value]) => {
    if (value.trim()) params.set(name, value.trim())
  })
  params.set('page', String(page))
  return params.toString()
}

/** One page of the changes that match, the newest first */
export function useAuditLog(filters: AuditFilters, page: number) {
  return useQuery({
    queryKey: ['admin', 'audit-logs', filters, page],
    queryFn: ({ signal }) => api.get<AuditLogPage>(`${PATH}?${auditQuery(filters, page)}`, signal),
    placeholderData: keepPreviousData,
  })
}

/** The actions and tables that have at least one change */
export function useAuditFilterOptions() {
  return useQuery({
    queryKey: ['admin', 'audit-logs', 'filter-options'],
    queryFn: ({ signal }) => api.get<AuditLogFilterOptions>(`${PATH}/filter-options`, signal),
  })
}
