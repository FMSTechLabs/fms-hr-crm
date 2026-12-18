import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../../context/AuthContext'
import { getDashboard, type DashboardResponse } from '../../api/tenantApi'
import { managesTenant } from '../../auth/roles'

function StatCard({ label, value, color, to }: { label: string; value: number; color: string; to?: string }) {
  const navigate = useNavigate()
  return (
    <div
      style={{ ...s.card, borderTop: `4px solid ${color}`, cursor: to ? 'pointer' : 'default' }}
      onClick={() => to && navigate(to)}
    >
      <div style={{ fontSize: 36, fontWeight: 700, color }}>{value}</div>
      <div style={{ fontSize: 13, color: '#64748b', marginTop: 4 }}>{label}</div>
    </div>
  )
}

export default function TenantDashboardPage() {
  const { user } = useAuth()
  const [stats,   setStats]   = useState<DashboardResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [error,   setError]   = useState('')

  useEffect(() => {
    if (!user) return
    getDashboard(user.role)
      .then(setStats)
      .catch(() => setError('Could not load the dashboard. Make sure the HR CRM app is running on port 8080.'))
      .finally(() => setLoading(false))
  }, [user])

  return (
    <div style={s.page}>
      <div style={s.header}>
        <div>
          <h2 style={s.heading}>Dashboard</h2>
          <p style={s.welcome}>Welcome back, {user?.name} · {user?.tenantName}</p>
        </div>
      </div>

      {loading ? (
        <p style={s.msg}>Loading…</p>
      ) : error ? (
        <div style={s.errorBanner}>{error}</div>
      ) : stats ? (
        <>
          <div style={s.cardGrid}>
            <StatCard label="Total Leads"   value={stats.totalLeads}      color="#3b82f6" to="/tenant/leads" />
            <StatCard label="Clients"       value={stats.totalClients}    color="#22c55e" to="/tenant/clients" />
            <StatCard label="Properties"    value={stats.totalProperties} color="#8b5cf6" to="/tenant/properties" />
            <StatCard label="Total Deals"   value={stats.totalDeals}      color="#f59e0b" to="/tenant/deals" />
            <StatCard label="Open Deals"    value={stats.openDeals}       color="#06b6d4" to="/tenant/deals" />
            <StatCard label="Closed Won"    value={stats.closedDeals}     color="#22c55e" to="/tenant/deals" />
          </div>

          {managesTenant(user?.role) && (
            <div style={s.quickLinks}>
              <h3 style={s.subHeading}>Admin Quick Actions</h3>
              <div style={s.linkGrid}>
                {[
                  { label: 'Manage Users',  to: '/tenant/admin/users',    color: '#3b82f6' },
                  { label: 'Manage Teams',  to: '/tenant/admin/teams',    color: '#8b5cf6' },
                  { label: 'Settings',      to: '/tenant/admin/settings', color: '#64748b' },
                ].map(({ label, to, color }) => (
                  <QuickLink key={to} label={label} to={to} color={color} />
                ))}
              </div>
            </div>
          )}
        </>
      ) : null}
    </div>
  )
}

function QuickLink({ label, to, color }: { label: string; to: string; color: string }) {
  const navigate = useNavigate()
  return (
    <button
      style={{ ...s.quickLink, borderLeft: `3px solid ${color}` }}
      onClick={() => navigate(to)}
    >
      {label} →
    </button>
  )
}

const s: Record<string, React.CSSProperties> = {
  page:       { padding: '32px 40px' },
  header:     { marginBottom: 28 },
  heading:    { margin: 0, fontSize: 24, fontWeight: 700, color: '#1e293b' },
  welcome:    { margin: '4px 0 0', fontSize: 14, color: '#64748b' },
  subHeading: { margin: '0 0 14px', fontSize: 16, fontWeight: 600, color: '#1e293b' },
  cardGrid:   { display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(160px, 1fr))', gap: 16, marginBottom: 32 },
  card:       { background: '#fff', borderRadius: 10, padding: '20px 24px', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  quickLinks: { background: '#fff', borderRadius: 10, padding: '20px 24px', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  linkGrid:   { display: 'flex', gap: 12, flexWrap: 'wrap' },
  quickLink:  { padding: '10px 16px', background: '#f8fafc', border: 'none', borderRadius: 6, fontSize: 13, fontWeight: 600, cursor: 'pointer', color: '#1e293b' },
  errorBanner:{ background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '14px 18px', borderRadius: 8, fontSize: 14, marginBottom: 24 },
  msg:        { padding: '32px', color: '#64748b', textAlign: 'center' },
}
