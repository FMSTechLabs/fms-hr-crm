import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { acceptInvitation, previewInvitation, type InvitationPreview } from '../api/authApi'

/** TENANT_ADMIN → "Tenant Admin". */
const readableRole = (role: string) =>
  role.split('_').map((w) => w.charAt(0) + w.slice(1).toLowerCase()).join(' ')

const errorOf = (err: unknown, fallback: string) =>
  (err as { response?: { data?: { error?: string } } })?.response?.data?.error ?? fallback

/**
 * Opened from the invitation email. The token sits after "#" in the link, so it never reaches a server log;
 * it is sent to the API in a request body only.
 */
export default function AcceptInvitationPage() {
  const navigate = useNavigate()
  const [token]                     = useState(() => new URLSearchParams(window.location.hash.slice(1)).get('token') ?? '')
  const [preview,  setPreview]      = useState<InvitationPreview | null>(null)
  const [error,    setError]        = useState('')
  const [password, setPassword]     = useState('')
  const [confirm,  setConfirm]      = useState('')
  const [terms,    setTerms]        = useState(false)
  const [busy,     setBusy]         = useState(false)

  useEffect(() => {
    if (!token) {
      setError('This invitation link is incomplete. Open it again from the email.')
      return
    }
    previewInvitation(token)
      .then(setPreview)
      .catch((err) => setError(errorOf(err, 'This invitation link is not valid.')))
  }, [token])

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    const existing = preview?.existingAccount ?? false
    if (!existing && password !== confirm) {
      setError('The two passwords do not match.')
      return
    }
    setError('')
    setBusy(true)
    try {
      await acceptInvitation(token, existing ? null : password, terms)
      // drop the token from the address bar and history
      window.history.replaceState(null, '', '/accept-invitation')
      navigate('/login', { replace: true, state: { message: existing
        ? `You have joined ${preview?.workspaceName ?? 'the organisation'}. Sign in with your usual password.`
        : 'Your account is active. Sign in with your new password.' } })
    } catch (err: unknown) {
      setError(errorOf(err, 'Could not accept the invitation.'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <div style={styles.container}>
      <div style={styles.card}>
        <h1 style={styles.title}>Join {preview?.workspaceName ?? 'HR CRM'}</h1>
        {preview && (
          <p style={styles.subtitle}>
            You are invited as <strong>{readableRole(preview.role)}</strong>.<br />
            {preview.existingAccount
              ? <>Sign in as <strong>{preview.email}</strong> with your usual password after joining.</>
              : <>Choose a password for <strong>{preview.email}</strong>.</>}
          </p>
        )}
        {error && <div style={styles.alert}>{error}</div>}

        {preview && (
          <form onSubmit={handleSubmit} style={styles.form}>
            {!preview.existingAccount && (<>
            <label style={styles.label} htmlFor="password">New password</label>
            <input id="password" style={styles.input} type="password" autoComplete="new-password" minLength={8}
                   maxLength={128} required value={password} onChange={(e) => setPassword(e.target.value)} autoFocus />
            <label style={styles.label} htmlFor="confirm">Repeat password</label>
            <input id="confirm" style={styles.input} type="password" autoComplete="new-password" required
                   value={confirm} onChange={(e) => setConfirm(e.target.value)} />
            </>)}
            <label style={styles.check}>
              <input type="checkbox" checked={terms} onChange={(e) => setTerms(e.target.checked)} required />
              <span>I accept the terms of service and the privacy policy.</span>
            </label>
            <button style={styles.btn} type="submit" disabled={busy || !terms}>
              {busy ? 'Activating…' : 'Activate my account'}
            </button>
          </form>
        )}

        <a href="/login" style={styles.link}>Back to sign in</a>
      </div>
    </div>
  )
}

const styles: Record<string, React.CSSProperties> = {
  container: { minHeight: '100vh', display: 'flex', alignItems: 'center', justifyContent: 'center', background: '#f1f5f9' },
  card:      { background: '#fff', borderRadius: 12, padding: '40px 36px', width: 380, boxShadow: '0 4px 24px rgba(0,0,0,0.08)' },
  title:     { margin: '0 0 8px', fontSize: 24, fontWeight: 700, color: '#1e293b' },
  subtitle:  { margin: '0 0 20px', color: '#64748b', fontSize: 14, lineHeight: 1.5 },
  alert:     { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '10px 14px', borderRadius: 6, marginBottom: 16, fontSize: 14 },
  form:      { display: 'flex', flexDirection: 'column', gap: 12 },
  label:     { fontSize: 13, fontWeight: 500, color: '#374151' },
  input:     { padding: '10px 12px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 14, outline: 'none' },
  check:     { display: 'flex', gap: 8, alignItems: 'flex-start', fontSize: 13, color: '#374151' },
  btn:       { marginTop: 8, padding: 12, background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 15, fontWeight: 600, cursor: 'pointer' },
  link:      { display: 'block', textAlign: 'center', marginTop: 16, color: '#3b82f6', fontSize: 13, textDecoration: 'none' },
}
