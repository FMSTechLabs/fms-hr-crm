import { useMemo, useState } from 'react'
import type { AppointmentResponse, AppointmentStatus } from '../../api/tenantApi'

interface Props {
  appointments: AppointmentResponse[]
  colors: Record<AppointmentStatus, string>
  label: (a: AppointmentResponse) => string
}

const DAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']

/** A month grid of appointments, weeks starting on Monday. Times are shown as they were entered. */
export default function AppointmentCalendar({ appointments, colors, label }: Props) {
  const today = new Date()
  const [month, setMonth] = useState(new Date(today.getFullYear(), today.getMonth(), 1))

  const byDay = useMemo(() => {
    const map = new Map<string, AppointmentResponse[]>()
    for (const a of appointments) {
      const key = a.scheduledAt.slice(0, 10)
      map.set(key, [...(map.get(key) ?? []), a])
    }
    map.forEach(list => list.sort((x, y) => x.scheduledAt.localeCompare(y.scheduledAt)))
    return map
  }, [appointments])

  const cells = useMemo(() => {
    const first = new Date(month)
    const offset = (first.getDay() + 6) % 7
    const start = new Date(first.getFullYear(), first.getMonth(), 1 - offset)
    return Array.from({ length: 42 }, (_, i) => new Date(start.getFullYear(), start.getMonth(), start.getDate() + i))
  }, [month])

  const key = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
  const move = (n: number) => setMonth(new Date(month.getFullYear(), month.getMonth() + n, 1))
  const todayKey = key(today)

  return (
    <div style={{ background: '#fff', borderRadius: 10, padding: 16, boxShadow: '0 1px 6px rgba(0,0,0,0.06)' }}>
      <div style={{ display: 'flex', alignItems: 'center', gap: 10, marginBottom: 12 }}>
        <button style={nav} onClick={() => move(-1)} aria-label="Previous month">‹</button>
        <strong style={{ minWidth: 150, textAlign: 'center', color: '#1e293b' }}>
          {month.toLocaleDateString(undefined, { month: 'long', year: 'numeric' })}
        </strong>
        <button style={nav} onClick={() => move(1)} aria-label="Next month">›</button>
        <button style={{ ...nav, width: 'auto', padding: '4px 10px' }} onClick={() => setMonth(new Date(today.getFullYear(), today.getMonth(), 1))}>Today</button>
      </div>
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(7, 1fr)', gap: 1, background: '#e2e8f0', border: '1px solid #e2e8f0' }}>
        {DAYS.map(d => <div key={d} style={{ background: '#f8fafc', padding: 6, fontSize: 11, fontWeight: 700, color: '#64748b' }}>{d}</div>)}
        {cells.map(d => {
          const k = key(d)
          const list = byDay.get(k) ?? []
          const outside = d.getMonth() !== month.getMonth()
          return (
            <div key={k} style={{ background: outside ? '#f8fafc' : '#fff', minHeight: 92, padding: 4, display: 'grid', alignContent: 'start', gap: 2 }}>
              <span style={{ fontSize: 12, fontWeight: k === todayKey ? 700 : 400, color: k === todayKey ? '#2563eb' : outside ? '#cbd5e1' : '#334155' }}>{d.getDate()}</span>
              {list.slice(0, 3).map(a => (
                <div key={a.id} title={`${a.scheduledAt.slice(11, 16)} ${label(a)} (${a.status})`}
                     style={{ fontSize: 11, padding: '2px 4px', borderRadius: 4, background: `${colors[a.status]}22`, color: '#0f172a', borderLeft: `3px solid ${colors[a.status]}`, overflow: 'hidden', whiteSpace: 'nowrap', textOverflow: 'ellipsis' }}>
                  {a.scheduledAt.slice(11, 16)} {label(a)}
                </div>
              ))}
              {list.length > 3 && <span style={{ fontSize: 11, color: '#64748b' }}>+{list.length - 3} more</span>}
            </div>
          )
        })}
      </div>
    </div>
  )
}

const nav: React.CSSProperties = { width: 28, height: 28, border: '1px solid #cbd5e1', background: '#fff', borderRadius: 6, cursor: 'pointer' }
