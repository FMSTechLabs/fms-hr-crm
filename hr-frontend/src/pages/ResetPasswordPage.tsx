import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { resetPassword } from '../api/authApi'
import AuthCard, { apiError, authStyles as s, linkToken, PASSWORD_HINT } from '../components/AuthCard'

/** Opened from a password-reset email; the token is after "#". */
export default function ResetPasswordPage() {
  const navigate = useNavigate()
  const [token]                 = useState(linkToken)
  const [password, setPassword] = useState('')
  const [confirm,  setConfirm]  = useState('')
  const [error,    setError]    = useState(token ? '' : 'This link is incomplete. Open it again from the email.')
  const [busy,     setBusy]     = useState(false)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    if (password !== confirm) {
      setError('The two passwords do not match.')
      return
    }
    setError('')
    setBusy(true)
    try {
      await resetPassword(token, password)
      window.history.replaceState(null, '', '/reset-password')
      navigate('/login', { replace: true, state: { message: 'Password changed. Sign in with your new password.' } })
    } catch (err: unknown) {
      setError(apiError(err, 'Could not reset the password.'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthCard title="Choose a new password">
      {error && <div style={s.alert}>{error}</div>}
      {token && (
        <form onSubmit={handleSubmit} style={s.form}>
          <p style={s.text}>{PASSWORD_HINT} You will be signed out on every device.</p>
          <label style={s.label} htmlFor="password">New password</label>
          <input id="password" style={s.input} type="password" autoComplete="new-password" minLength={8} maxLength={128}
                 required autoFocus value={password} onChange={(e) => setPassword(e.target.value)} />
          <label style={s.label} htmlFor="confirm">Repeat password</label>
          <input id="confirm" style={s.input} type="password" autoComplete="new-password" required
                 value={confirm} onChange={(e) => setConfirm(e.target.value)} />
          <button style={s.btn} type="submit" disabled={busy}>{busy ? 'Saving…' : 'Set new password'}</button>
        </form>
      )}
    </AuthCard>
  )
}
