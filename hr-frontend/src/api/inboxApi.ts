import { useEffect, useState } from 'react'
import api from './axios'

export interface InboxItem {
  id: string; category: string; title: string; body: string | null; link: string | null; createdAt: string; read: boolean
}
export interface InboxPage { content: InboxItem[]; totalElements: number; unread: number }
export interface NotificationChoice { category: string; label: string; inApp: boolean; email: boolean }

const B = '/api/notifications'
export const getInbox = (unreadOnly = false) => api.get<InboxPage>(B, { params: { unreadOnly, size: 50 } }).then(r => r.data)
export const getUnreadCount = () => api.get<{ unread: number }>(`${B}/unread-count`).then(r => r.data.unread)
export const markRead = (id: string) => api.post<InboxItem>(`${B}/${id}/read`).then(r => r.data)
export const markAllRead = () => api.post(`${B}/read-all`).then(r => r.data)
export const getNotificationChoices = () => api.get<NotificationChoice[]>(`${B}/preferences`).then(r => r.data)
export const saveNotificationChoices = (choices: NotificationChoice[]) =>
  api.put<NotificationChoice[]>(`${B}/preferences`, { choices }).then(r => r.data)

/** Event the inbox page sends after marking items read, so the sidebar count updates at once. */
export const INBOX_CHANGED = 'inbox-changed'

/** The number of unread notifications, checked every minute and when the inbox changes. */
export function useUnreadCount() {
  const [count, setCount] = useState(0)
  useEffect(() => {
    let alive = true
    const load = () => getUnreadCount().then(n => { if (alive) setCount(n) }).catch(() => {})
    load()
    const timer = window.setInterval(load, 60_000)
    window.addEventListener(INBOX_CHANGED, load)
    return () => { alive = false; window.clearInterval(timer); window.removeEventListener(INBOX_CHANGED, load) }
  }, [])
  return count
}
