import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { readableRole } from '../auth/roles'

/** Shown after sign-in to people who belong to more than one organisation, and from the sidebar. */
export default function ChooseOrganisationPage() {
  const { memberships, switchOrganisation } = useAuth()
  const navigate = useNavigate()
  const [busy, setBusy] = useState<string | null>(null)
  const [error, setError] = useState('')

  const choose = async (tenantId: string, current: boolean) => {
    setError('')
    if (!current) {
      setBusy(tenantId)
      try {
        await switchOrganisation(tenantId)
      } catch (err: unknown) {
        const apiMessage = (err as { response?: { data?: { error?: string } } })?.response?.data?.error
        setError(apiMessage ?? 'Could not open that organisation. Please try again.')
        setBusy(null)
        return
      }
    }
    navigate('/tenant/dashboard', { replace: true })
  }

  return (
    <div style={styles.page}>
      <h1 style={styles.title}>Choose an organisation</h1>
      <p style={styles.hint}>You belong to more than one. You can switch at any time from the menu.</p>
      {error && <div style={styles.error}>{error}</div>}
      <div style={styles.list}>
        {memberships.map((m) => (
          <button key={m.tenantId} style={{ ...styles.card, borderColor: m.current ? '#3b82f6' : '#e2e8f0' }}
                  disabled={busy !== null} onClick={() => choose(m.tenantId, m.current)}>
            <span style={styles.name}>{m.tenantName ?? 'Organisation'}</span>
            <span style={styles.role}>{readableRole(m.role)}{m.current ? ' · current' : ''}</span>
            {busy === m.tenantId && <span style={styles.role}>Opening…</span>}
          </button>
        ))}
      </div>
    </div>
  )
}

const styles: Record<string, React.CSSProperties> = {
  page:  { padding: '2.5rem', maxWidth: 560 },
  title: { fontSize: '1.5rem', fontWeight: 700, color: '#0f172a', margin: 0 },
  hint:  { color: '#64748b', margin: '0.5rem 0 1.5rem' },
  error: { background: '#fef2f2', color: '#b91c1c', padding: '0.75rem 1rem', borderRadius: 8, marginBottom: '1rem' },
  list:  { display: 'flex', flexDirection: 'column', gap: '0.75rem' },
  card:  { display: 'flex', flexDirection: 'column', alignItems: 'flex-start', gap: 4, padding: '1rem 1.25rem',
           background: '#fff', border: '2px solid', borderRadius: 10, cursor: 'pointer', textAlign: 'left' },
  name:  { fontWeight: 600, color: '#0f172a', fontSize: '1rem' },
  role:  { color: '#64748b', fontSize: '0.85rem' },
}
