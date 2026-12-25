// Uploaded files (ATC-101). Screens normally use the FileUpload and StoredPhoto components
// (components/files), which use these.
import { useMutation, useQuery } from '@tanstack/react-query'
import { api } from './client'
import type { components, operations } from './generated/schema'

/** The same limits as on the server (FileService, PhotoCleaner) */
export const MAX_FILE_BYTES = 5 * 1024 * 1024
export const PHOTO_TYPES = ['image/jpeg', 'image/png']

export type FilePurpose = NonNullable<operations['uploadFile']['parameters']['query']>['purpose']
type FileUploaded = components['schemas']['FileUploadedResponse']
type FileLink = components['schemas']['FileLink']

/** Sends one photo and gives back the ID of the saved file. */
export function useUploadFile(purpose: FilePurpose) {
  return useMutation({
    mutationFn: async (file: File) => {
      const form = new FormData()
      form.append('file', file)
      const uploaded = await api.upload<FileUploaded>(`/api/shared/files?purpose=${purpose}`, form)
      return uploaded.fileId ?? 0
    },
  })
}

/** Removes a photo that was uploaded but is not used. The server refuses when a record uses it. */
export function deleteFile(fileId: number): Promise<void> {
  return api.delete(`/api/shared/files/${fileId}`)
}

/** A link to one of my own files. The link works for 10 minutes, so it is asked for again before. */
export function useFileLink(fileId: number) {
  return useQuery({
    queryKey: ['shared', 'files', fileId],
    queryFn: ({ signal }) => api.get<FileLink>(`/api/shared/files/${fileId}`, signal),
    staleTime: 8 * 60 * 1000,
    gcTime: 8 * 60 * 1000,
  })
}
