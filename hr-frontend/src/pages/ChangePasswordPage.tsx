import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { changePassword } from '../api/authApi'

export default function ChangePasswordPage() {
  const { user, mustChangePassword, logout } = useAuth()
  const navigate = useNavigate()
  const [form, setForm]       = useState({ current: '', next: '', confirm: '' })
  const [error, setError]     = useState('')
  const [saving, setSaving]   = useState(false)

  const home = user?.userType === 'PLATFORM' ? '/platform/dashboard' : '/tenant/dashboard'

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    setError('')
    if (form.next.length < 8)        return setError('The new password must be at least 8 characters.')
    if (form.next !== form.confirm)  return setError('The new passwords do not match.')
    if (form.next === form.current)  return setError('Choose a password different from the current one.')
    setSaving(true)
    try {
      await changePassword(form.current, form.next)
      // The server signs out every session after a password change, so sign in again.
      await logout()
      navigate('/login', { replace: true, state: { message: 'Password changed. Please sign in with your new password.' } })
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { error?: string } } })?.response?.data?.error
      setError(msg ?? 'Could not change the password.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <div style={s.page}>
      <form style={s.card} onSubmit={handleSubmit}>
        <h2 style={s.heading}>Change password</h2>
        {mustChangePassword && (
          <p style={s.notice}>You are using a temporary password. Please choose a new one.</p>
        )}
        {error && <div style={s.error}>{error}</div>}
        {([['current', 'Current password'], ['next', 'New password'], ['confirm', 'Confirm new password']] as const).map(([key, label]) => (
          <div key={key} style={{ marginBottom: 14 }}>
            <label style={s.label}>{label}</label>
            <input
              style={s.input}
              type="password"
              required
              value={form[key]}
              onChange={(e) => setForm((f) => ({ ...f, [key]: e.target.value }))}
            />
          </div>
        ))}
        <div style={{ display: 'flex', gap: 10, marginTop: 6 }}>
          <button style={s.primaryBtn} type="submit" disabled={saving}>{saving ? 'Saving…' : 'Change password'}</button>
          <button style={s.secondaryBtn} type="button" onClick={() => navigate(home)}>
            {mustChangePassword ? 'Later' : 'Cancel'}
          </button>
        </div>
      </form>
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  page:         { padding: '32px 40px' },
  card:         { background: '#fff', borderRadius: 10, padding: 28, maxWidth: 420, boxShadow: '0 1px 3px rgba(0,0,0,.08)' },
  heading:      { margin: '0 0 12px', fontSize: 22, fontWeight: 700, color: '#1e293b' },
  notice:       { background: '#fef3c7', color: '#92400e', padding: '10px 12px', borderRadius: 6, fontSize: 13, margin: '0 0 16px' },
  error:        { background: '#fee2e2', color: '#b91c1c', padding: '10px 12px', borderRadius: 6, fontSize: 13, marginBottom: 14 },
  label:        { display: 'block', fontSize: 12, fontWeight: 600, color: '#475569', marginBottom: 4 },
  input:        { width: '100%', padding: '9px 10px', border: '1px solid #cbd5e1', borderRadius: 6, fontSize: 14, boxSizing: 'border-box' },
  primaryBtn:   { background: '#3b82f6', color: '#fff', border: 'none', padding: '9px 16px', borderRadius: 6, fontWeight: 600, cursor: 'pointer' },
  secondaryBtn: { background: 'none', color: '#475569', border: '1px solid #cbd5e1', padding: '9px 16px', borderRadius: 6, cursor: 'pointer' },
}
