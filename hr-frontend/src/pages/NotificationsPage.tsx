import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { apiError } from '../api/accountApi'
import {
  getInbox, getNotificationChoices, INBOX_CHANGED, markAllRead, markRead, saveNotificationChoices,
  type InboxItem, type NotificationChoice,
} from '../api/inboxApi'

/** The signed-in person's notifications, and how they want to be told about each kind. */
export default function NotificationsPage() {
  const navigate = useNavigate()
  const [items, setItems] = useState<InboxItem[]>([])
  const [choices, setChoices] = useState<NotificationChoice[]>([])
  const [error, setError] = useState('')
  const [saved, setSaved] = useState('')

  const load = () => getInbox().then(p => setItems(p.content)).catch(e => setError(apiError(e, 'Could not load notifications.')))
  useEffect(() => { load(); getNotificationChoices().then(setChoices).catch(() => setChoices([])) }, [])
  const changed = () => window.dispatchEvent(new Event(INBOX_CHANGED))

  const open = async (item: InboxItem) => {
    if (!item.read) { await markRead(item.id).catch(() => {}); changed() }
    if (item.link) navigate(item.link); else load()
  }
  const readAll = async () => { await markAllRead().catch(() => {}); changed(); load() }
  const save = async () => {
    setSaved('')
    try { setChoices(await saveNotificationChoices(choices)); setSaved('Saved.') } catch (e) { setError(apiError(e, 'Could not save.')) }
  }
  const toggle = (i: number, key: 'inApp' | 'email') => setChoices(choices.map((c, j) => (j === i ? { ...c, [key]: !c[key] } : c)))

  return (
    <div style={{ padding: 32, maxWidth: 860, display: 'grid', gap: 16 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <h2 style={{ margin: 0, color: '#1e293b' }}>Notifications</h2>
        {items.some(i => !i.read) && <button style={button} onClick={readAll}>Mark all read</button>}
      </div>
      {error && <div style={{ color: '#b91c1c' }}>{error}</div>}
      <section style={card}>
        {items.length === 0 && <p style={muted}>Nothing yet.</p>}
        {items.map(item => (
          <button key={item.id} onClick={() => open(item)} style={{ ...row, background: item.read ? '#fff' : '#eff6ff' }}>
            <div style={{ fontWeight: item.read ? 400 : 600 }}>{item.title}</div>
            {item.body && <div style={muted}>{item.body}</div>}
            <div style={{ ...muted, fontSize: 12 }}>{new Date(item.createdAt).toLocaleString()}</div>
          </button>
        ))}
      </section>
      <section style={card}>
        <strong>How to tell me</strong>
        <table style={{ borderCollapse: 'collapse', fontSize: 14 }}>
          <thead><tr style={{ color: '#64748b', textAlign: 'left' }}><th style={cell}></th><th style={cell}>In the app</th><th style={cell}>Email</th></tr></thead>
          <tbody>
            {choices.map((c, i) => (
              <tr key={c.category} style={{ borderTop: '1px solid #f1f5f9' }}>
                <td style={cell}>{c.label}</td>
                <td style={cell}><input type="checkbox" checked={c.inApp} onChange={() => toggle(i, 'inApp')} aria-label={`${c.label} in the app`} /></td>
                <td style={cell}><input type="checkbox" checked={c.email} onChange={() => toggle(i, 'email')} aria-label={`${c.label} by email`} /></td>
              </tr>
            ))}
          </tbody>
        </table>
        <p style={muted}>Invitations, password resets and other account emails always go out.</p>
        <div style={{ display: 'flex', gap: 12, alignItems: 'center' }}>
          <button style={{ ...button, background: '#2563eb', color: '#fff', border: 'none' }} onClick={save}>Save</button>
          {saved && <span style={{ color: '#166534', fontSize: 13 }}>{saved}</span>}
        </div>
      </section>
    </div>
  )
}

const card: React.CSSProperties = { background: '#fff', border: '1px solid #e2e8f0', borderRadius: 10, padding: 16, display: 'grid', gap: 8 }
const row: React.CSSProperties = { textAlign: 'left', border: '1px solid #e2e8f0', borderRadius: 8, padding: '10px 12px', cursor: 'pointer', display: 'grid', gap: 2, font: 'inherit', color: '#0f172a' }
const muted: React.CSSProperties = { fontSize: 13, color: '#64748b', margin: 0 }
const cell: React.CSSProperties = { padding: '8px 12px' }
const button: React.CSSProperties = { background: '#fff', color: '#334155', border: '1px solid #cbd5e1', borderRadius: 6, padding: '7px 14px', cursor: 'pointer' }
