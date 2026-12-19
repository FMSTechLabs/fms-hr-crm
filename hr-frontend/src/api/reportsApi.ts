import api from './axios'
import { downloadPdf } from './billingApi'

const B = '/api/tenant/admin/reports'

export interface ReportInfo { id: string; title: string; description: string }
export interface ReportTable {
  report: string; title: string; description: string; from: string; to: string
  columns: string[]; rows: (string | number)[][]
}

export const listReports = () => api.get<ReportInfo[]>(B).then(r => r.data)

export const runReport = (id: string, from: string, to: string) =>
  api.get<ReportTable>(`${B}/${id}`, { params: { from, to } }).then(r => r.data)

export const exportReport = (id: string, from: string, to: string, format: 'csv' | 'xlsx') =>
  downloadPdf(`${B}/${id}/export?format=${format}&from=${from}&to=${to}`,
    `${id.toLowerCase().replace(/_/g, '-')}-${from}-to-${to}.${format}`)
