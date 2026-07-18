import { useState } from 'react'
import { resetUserPassword, unlockUser } from '../../api/platformApi'

export default function SupportPage() {
  const [resetEmail,    setResetEmail]    = useState('')
  const [newPassword,   setNewPassword]   = useState('')
  const [unlockEmail,   setUnlockEmail]   = useState('')
  const [resetLoading,  setResetLoading]  = useState(false)
  const [unlockLoading, setUnlockLoading] = useState(false)
  const [messages,      setMessages]      = useState<Array<{ type: 'success' | 'error'; text: string }>>([])

  const notify = (type: 'success' | 'error', text: string) => {
    setMessages((m) => [...m, { type, text }])
    setTimeout(() => setMessages((m) => m.slice(1)), 5000)
  }

  const handleReset = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!resetEmail || !newPassword) return
    setResetLoading(true)
    try {
      await resetUserPassword(resetEmail, newPassword)
      notify('success', `Password reset for ${resetEmail}. User must change on next login.`)
      setResetEmail('')
      setNewPassword('')
    } catch {
      notify('error', 'Failed to reset password. Check the email address.')
    } finally {
      setResetLoading(false)
    }
  }

  const handleUnlock = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!unlockEmail) return
    setUnlockLoading(true)
    try {
      await unlockUser(unlockEmail)
      notify('success', `User ${unlockEmail} has been unlocked.`)
      setUnlockEmail('')
    } catch {
      notify('error', 'Failed to unlock user. Check the email address.')
    } finally {
      setUnlockLoading(false)
    }
  }

  return (
    <div style={s.page}>
      <h2 style={s.heading}>Support Tools</h2>
      <p style={s.subtitle}>Administrative tools for user account management across all tenants.</p>

      {/* Notifications */}
      <div style={{ display: 'flex', flexDirection: 'column', gap: 8, marginBottom: messages.length ? 20 : 0 }}>
        {messages.map((m, i) => (
          <div key={i} style={m.type === 'success' ? s.successBanner : s.errorBanner}>{m.text}</div>
        ))}
      </div>

      <div style={s.grid}>
        {/* Reset Password */}
        <div style={s.card}>
          <div style={s.cardIcon} title="Reset Password">🔑</div>
          <h3 style={s.cardTitle}>Reset User Password</h3>
          <p style={s.cardDesc}>
            Set a temporary password for any user. The user will be required to change it on next login.
          </p>
          <form onSubmit={handleReset}>
            <div style={s.field}>
              <label style={s.label}>User Email</label>
              <input
                style={s.input}
                type="email"
                required
                placeholder="user@company.com"
                value={resetEmail}
                onChange={(e) => setResetEmail(e.target.value)}
              />
            </div>
            <div style={s.field}>
              <label style={s.label}>New Temporary Password</label>
              <input
                style={s.input}
                type="password"
                required
                placeholder="Minimum 8 characters"
                minLength={8}
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
              />
            </div>
            <button style={s.primaryBtn} type="submit" disabled={resetLoading}>
              {resetLoading ? 'Resetting…' : 'Reset Password'}
            </button>
          </form>
        </div>

        {/* Unlock User */}
        <div style={s.card}>
          <div style={s.cardIcon} title="Unlock User">🔓</div>
          <h3 style={s.cardTitle}>Unlock User Account</h3>
          <p style={s.cardDesc}>
            Reactivate a suspended or locked user account. Their status will be set back to ACTIVE.
          </p>
          <form onSubmit={handleUnlock}>
            <div style={s.field}>
              <label style={s.label}>User Email</label>
              <input
                style={s.input}
                type="email"
                required
                placeholder="locked@company.com"
                value={unlockEmail}
                onChange={(e) => setUnlockEmail(e.target.value)}
              />
            </div>
            <button style={{ ...s.primaryBtn, background: '#22c55e' }} type="submit" disabled={unlockLoading}>
              {unlockLoading ? 'Unlocking…' : 'Unlock Account'}
            </button>
          </form>
        </div>
      </div>
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  page:         { padding: '32px 40px' },
  heading:      { margin: 0, fontSize: 24, fontWeight: 700, color: '#1e293b' },
  subtitle:     { margin: '6px 0 28px', fontSize: 14, color: '#64748b' },
  grid:         { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 24 },
  card:         { background: '#fff', borderRadius: 12, padding: 28, boxShadow: '0 1px 8px rgba(0,0,0,0.08)' },
  cardIcon:     { fontSize: 28, marginBottom: 12 },
  cardTitle:    { margin: '0 0 8px', fontSize: 18, fontWeight: 700, color: '#1e293b' },
  cardDesc:     { margin: '0 0 20px', fontSize: 13, color: '#64748b', lineHeight: 1.6 },
  field:        { marginBottom: 14 },
  label:        { display: 'block', fontSize: 13, fontWeight: 500, color: '#374151', marginBottom: 4 },
  input:        { width: '100%', padding: '9px 12px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 14, boxSizing: 'border-box' },
  primaryBtn:   { padding: '10px 20px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 14, fontWeight: 600, cursor: 'pointer', marginTop: 4 },
  successBanner:{ background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, fontSize: 14 },
  errorBanner:  { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, fontSize: 14 },
}
