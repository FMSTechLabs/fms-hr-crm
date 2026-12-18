import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { readableRole } from '../auth/roles'
import {
  endOtherSessions, endSession, getLoginHistory, getSessions, type LoginEvent, type SessionInfo,
} from '../api/authApi'

const OUTCOME_LABEL: Record<string, string> = {
  SUCCESS: 'Signed in',
  WRONG_PASSWORD: 'Wrong password',
  UNKNOWN_EMAIL: 'Unknown email',
  LOCKED_OUT: 'Locked out after failed attempts',
  ACCOUNT_BLOCKED: 'Account blocked',
  ORGANISATION_BLOCKED: 'Organisation blocked',
}

const when = (iso: string | null) => (iso ? new Date(iso).toLocaleString() : '—')

/** "Mozilla/5.0 (Macintosh…) … Chrome/120" → "Chrome on Mac", good enough to recognise a device. */
const device = (agent: string | null) => {
  if (!agent) return 'Unknown device'
  const browser = /Edg\//.test(agent) ? 'Edge' : /Chrome\//.test(agent) ? 'Chrome' : /Firefox\//.test(agent) ? 'Firefox'
    : /Safari\//.test(agent) ? 'Safari' : 'Browser'
  const os = /iPhone|iPad/.test(agent) ? 'iOS' : /Android/.test(agent) ? 'Android' : /Mac OS X|Macintosh/.test(agent) ? 'Mac'
    : /Windows/.test(agent) ? 'Windows' : /Linux/.test(agent) ? 'Linux' : ''
  return os ? `${browser} on ${os}` : browser
}

/** The signed-in person's own account: password, devices, sign-in history and organisations. */
export default function SecurityPage() {
  const { user, memberships } = useAuth()
  const [sessions, setSessions] = useState<SessionInfo[]>([])
  const [history,  setHistory]  = useState<LoginEvent[]>([])
  const [error,    setError]    = useState('')
  const [notice,   setNotice]   = useState('')

  const load = () => {
    getSessions().then(setSessions).catch(() => setError('Could not load your devices.'))
    getLoginHistory().then(setHistory).catch(() => setError('Could not load your sign-in history.'))
  }
  useEffect(load, [])

  const signOut = async (id: string) => {
    try {
      await endSession(id)
      setNotice('That device is signed out.')
      load()
    } catch {
      setError('Could not sign out that device.')
    }
  }

  const signOutOthers = async () => {
    if (!confirm('Sign out every other device?')) return
    try {
      await endOtherSessions()
      setNotice('Every other device is signed out.')
      load()
    } catch {
      setError('Could not sign out the other devices.')
    }
  }

  const others = sessions.filter((x) => !x.current).length

  return (
    <div style={s.page}>
      <h2 style={s.heading}>Account security</h2>
      {notice && <div style={s.notice}>{notice}</div>}
      {error  && <div style={s.error}>{error}</div>}

      <section style={s.card}>
        <div style={s.row}>
          <div>
            <h3 style={s.title}>Password</h3>
            <p style={s.hint}>Signed in as {user?.email}. Changing your password signs out your other devices.</p>
          </div>
          <Link to="/change-password" style={s.button}>Change password</Link>
        </div>
      </section>

      {memberships.length > 1 && (
        <section style={s.card}>
          <div style={s.row}>
            <h3 style={s.title}>Organisations</h3>
            <Link to="/choose-organisation" style={s.button}>Switch</Link>
          </div>
          {memberships.map((m) => (
            <div key={m.tenantId} style={s.line}>
              <span>{m.tenantName ?? 'Organisation'}{m.current && <strong> · current</strong>}</span>
              <span style={s.muted}>{readableRole(m.role)}</span>
            </div>
          ))}
        </section>
      )}

      <section style={s.card}>
        <div style={s.row}>
          <h3 style={s.title}>Signed-in devices</h3>
          {others > 0 && <button style={s.button} onClick={signOutOthers}>Sign out all other devices</button>}
        </div>
        {sessions.map((x) => (
          <div key={x.id} style={s.line}>
            <span>
              {device(x.userAgent)}{x.current && <strong> · this device</strong>}
              <span style={s.muted}> · {x.ipAddress ?? 'unknown address'}</span>
            </span>
            <span style={s.muted}>
              last used {when(x.lastUsedAt ?? x.createdAt)}
              {!x.current && <button style={s.link} onClick={() => signOut(x.id)}>Sign out</button>}
            </span>
          </div>
        ))}
      </section>

      <section style={s.card}>
        <h3 style={s.title}>Recent sign-ins</h3>
        <p style={s.hint}>If you don't recognise an attempt, change your password.</p>
        {history.length === 0 && <p style={s.muted}>No sign-ins yet.</p>}
        {history.map((e, i) => (
          <div key={i} style={s.line}>
            <span style={{ color: e.outcome === 'SUCCESS' ? '#166534' : '#b91c1c' }}>
              {OUTCOME_LABEL[e.outcome] ?? e.outcome}
            </span>
            <span style={s.muted}>{when(e.at)} · {device(e.userAgent)} · {e.ipAddress ?? 'unknown address'}</span>
          </div>
        ))}
      </section>
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  page:    { padding: '32px 40px', maxWidth: 860 },
  heading: { margin: '0 0 20px', fontSize: 24, fontWeight: 700, color: '#1e293b' },
  card:    { background: '#fff', borderRadius: 10, padding: '18px 22px', marginBottom: 16, boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  row:     { display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 16 },
  title:   { margin: '0 0 6px', fontSize: 16, fontWeight: 700, color: '#1e293b' },
  hint:    { margin: '0 0 8px', fontSize: 13, color: '#64748b' },
  line:    { display: 'flex', justifyContent: 'space-between', gap: 16, padding: '10px 0', borderTop: '1px solid #f1f5f9', fontSize: 13, color: '#1e293b', flexWrap: 'wrap' },
  muted:   { color: '#64748b', fontSize: 13 },
  button:  { padding: '8px 14px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, fontWeight: 600, cursor: 'pointer', textDecoration: 'none', whiteSpace: 'nowrap' },
  link:    { marginLeft: 12, background: 'none', border: 'none', color: '#b91c1c', cursor: 'pointer', fontSize: 13, padding: 0 },
  notice:  { background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  error:   { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
}
