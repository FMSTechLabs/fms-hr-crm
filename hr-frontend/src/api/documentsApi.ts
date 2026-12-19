import api from './axios'
import { downloadPdf } from './billingApi'
import type { RecordType } from './tenantApi'

const B = '/api/tenant/documents'

export interface DocumentView {
  id: string; entityType: RecordType; entityId: string; fileName: string; contentType: string
  sizeBytes: number; uploadedBy: string; createdAt: string
}

export const ACCEPTED_FILES = '.pdf,.png,.jpg,.jpeg,.webp,.docx,.xlsx,.pptx,.csv,.txt'

export const listDocuments = (entityType: RecordType, entityId: string) =>
  api.get<DocumentView[]>(B, { params: { entityType, entityId } }).then(r => r.data)

export const uploadDocument = (entityType: RecordType, entityId: string, file: File) => {
  const form = new FormData()
  form.append('file', file)
  return api.post<DocumentView>(B, form, { params: { entityType, entityId } }).then(r => r.data)
}

export const deleteDocument = (id: string) => api.delete(`${B}/${id}`)

/** Opens a short-lived signed link when the storage gives one, otherwise downloads through the app. */
export async function openDocument(d: DocumentView) {
  const { data } = await api.get<{ url: string | null }>(`${B}/${d.id}/link`)
  if (data.url) window.open(data.url, '_blank', 'noopener')
  else await downloadPdf(`${B}/${d.id}/content`, d.fileName)
}

export const fileSize = (bytes: number) =>
  bytes < 1024 ? `${bytes} B` : bytes < 1024 * 1024 ? `${(bytes / 1024).toFixed(0)} KB` : `${(bytes / 1024 / 1024).toFixed(1)} MB`
