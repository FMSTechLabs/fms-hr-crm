import api from './axios'

export type DeliveryStatus = 'PENDING' | 'SENDING' | 'SENT' | 'DEAD'
export interface Delivery {
  id: string; recipient: string; subject: string; status: DeliveryStatus; attempts: number; lastError: string | null
  createdAt: string; nextAttemptAt: string | null; sentAt: string | null
}
export interface DeliveryPage { content: Delivery[]; totalElements: number; page: number; size: number }

const P = '/api/platform/notifications/emails'
export const getDeliveries = (status?: DeliveryStatus, page = 0) =>
  api.get<DeliveryPage>(P, { params: { status, page, size: 50 } }).then(r => r.data)
export const getDeliveryCounts = () => api.get<Record<DeliveryStatus, number>>(`${P}/counts`).then(r => r.data)
export const retryDelivery = (id: string) => api.post<Delivery>(`${P}/${id}/retry`).then(r => r.data)
