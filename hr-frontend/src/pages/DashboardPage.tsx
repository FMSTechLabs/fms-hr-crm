import { useEffect, useState } from 'react'
import api from '../api/axios'

interface DashboardStats {
  totalLeads: number
  totalRecruiters: number
  stats: {
    countByStatus: Record<string, number>
  }
  recruiters: Array<{ id: string; name: string; active: boolean }>
}

const STATUS_COLORS: Record<string, string> = {
  NEW: '#3b82f6',
  CONTACTED: '#f59e0b',
  INTERESTED: '#10b981',
  CONVERTED: '#22c55e',
  NOT_INTERESTED: '#ef4444',
  CLOSED: '#6b7280',
}

export default function DashboardPage() {
  const [data, setData]     = useState<DashboardStats | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError]   = useState('')

  useEffect(() => {
    api.get<DashboardStats>('/api/dashboard/stats')
      .then((res) => setData(res.data))
      .catch(() => setError('Could not load the dashboard. Is the HR CRM app running on port 8080?'))
      .finally(() => setLoading(false))
  }, [])

  if (loading) return <p style={styles.msg}>Loading…</p>
  if (error)   return <p style={{ ...styles.msg, color: '#ef4444' }}>{error}</p>
  if (!data)   return null

  return (
    <div style={styles.page}>
      <h2 style={styles.heading}>Dashboard</h2>

      {/* Summary cards */}
      <div style={styles.cardGrid}>
        <StatCard label="Total Leads"     value={data.totalLeads} color="#3b82f6" />
        <StatCard label="Recruiters"      value={data.totalRecruiters} color="#8b5cf6" />
        {Object.entries(data.stats.countByStatus).map(([status, count]) => (
          <StatCard
            key={status}
            label={status.replace(/_/g, ' ')}
            value={count}
            color={STATUS_COLORS[status] ?? '#64748b'}
          />
        ))}
      </div>

      {/* Recent recruiters */}
      {data.recruiters.length > 0 && (
        <>
          <h3 style={styles.subHeading}>Recent Recruiters</h3>
          <table style={styles.table}>
            <thead>
              <tr>
                <th style={styles.th}>Name</th>
                <th style={styles.th}>Status</th>
              </tr>
            </thead>
            <tbody>
              {data.recruiters.map((r) => (
                <tr key={r.id}>
                  <td style={styles.td}>{r.name}</td>
                  <td style={styles.td}>
                    <span style={{ color: r.active ? '#22c55e' : '#ef4444' }}>
                      {r.active ? 'Active' : 'Inactive'}
                    </span>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </>
      )}
    </div>
  )
}

function StatCard({ label, value, color }: { label: string; value: number; color: string }) {
  return (
    <div style={{ ...styles.card, borderTop: `4px solid ${color}` }}>
      <div style={{ fontSize: 28, fontWeight: 700, color }}>{value}</div>
      <div style={{ fontSize: 13, color: '#64748b', marginTop: 4 }}>{label}</div>
    </div>
  )
}

const styles: Record<string, React.CSSProperties> = {
  page: { padding: '32px 40px', flex: 1 },
  heading: { margin: '0 0 24px', fontSize: 24, fontWeight: 700, color: '#1e293b' },
  subHeading: { margin: '32px 0 12px', fontSize: 18, fontWeight: 600, color: '#1e293b' },
  cardGrid: { display: 'flex', flexWrap: 'wrap', gap: 16 },
  card: {
    background: '#fff',
    borderRadius: 10,
    padding: '20px 24px',
    minWidth: 140,
    boxShadow: '0 1px 6px rgba(0,0,0,0.06)',
  },
  table: { width: '100%', borderCollapse: 'collapse', background: '#fff', borderRadius: 8 },
  th: {
    textAlign: 'left',
    padding: '10px 16px',
    background: '#f8fafc',
    fontSize: 12,
    fontWeight: 600,
    color: '#64748b',
    textTransform: 'uppercase',
    letterSpacing: 0.5,
  },
  td: { padding: '12px 16px', borderTop: '1px solid #f1f5f9', fontSize: 14, color: '#374151' },
  msg: { padding: 40, color: '#64748b', textAlign: 'center' },
}
