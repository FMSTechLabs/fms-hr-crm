import { useEffect, useState } from 'react'
import { getProvisioning, retryProvisioning, type ProvisioningStatus } from '../../api/platformApi'

const STEP_LABEL: Record<string, string> = {
  CREATE_SCHEMA:        'Create the tenant database',
  CREATE_ADMIN_LOGIN:   "Create the admin's login",
  CREATE_ADMIN_PROFILE: "Create the admin's profile",
  ACTIVATE:             'Switch the tenant on',
}

interface Props {
  tenantId: string
  /** Called after a retry, so the tenant list can refresh. */
  onChanged: () => void
}

/** A tenant's provisioning steps, the last error, and a retry for platform admins. */
export default function ProvisioningPanel({ tenantId, onChanged }: Props) {
  const [status,   setStatus]   = useState<ProvisioningStatus | null>(null)
  const [error,    setError]    = useState('')
  const [email,    setEmail]    = useState('')
  const [password, setPassword] = useState('')
  const [busy,     setBusy]     = useState(false)

  useEffect(() => {
    getProvisioning(tenantId)
      .then((s) => { setStatus(s); setEmail(s.adminEmail) })
      .catch(() => setError('Could not load the setup status.'))
  }, [tenantId])

  const retry = async () => {
    setBusy(true)
    setError('')
    try {
      const result = await retryProvisioning(tenantId, status?.needsAdminPassword
        ? { adminEmail: email, adminPassword: password }
        : {})
      setStatus(result)
      setPassword('')
      onChanged()
    } catch (e: unknown) {
      const message = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
      setError(message ?? 'Retry failed.')
    } finally {
      setBusy(false)
    }
  }

  if (!status) {
    return <div style={styles.panel}>{error || 'Loading setup status…'}</div>
  }

  return (
    <div style={styles.panel}>
      <div style={{ fontWeight: 600, marginBottom: 8 }}>
        Setup {status.status === 'SUCCEEDED' ? 'finished' : status.status === 'FAILED' ? 'failed' : 'in progress'}
        <span style={styles.muted}> · attempt {status.attempts}</span>
      </div>
      <ul style={styles.steps}>
        {status.steps.map((s) => (
          <li key={s.step} style={{ color: s.completed ? '#166534' : s.step === status.failedStep ? '#b91c1c' : '#64748b' }}>
            {s.completed ? '✓' : s.step === status.failedStep ? '✕' : '○'} {STEP_LABEL[s.step] ?? s.step}
          </li>
        ))}
      </ul>
      {status.lastError && status.status === 'FAILED' && (
        <div style={styles.error}>{status.lastError}</div>
      )}
      {error && <div style={styles.error}>{error}</div>}

      {status.status === 'FAILED' && (
        <div style={styles.retry}>
          {status.needsAdminPassword && (
            <>
              <input style={styles.input} type="email" value={email} placeholder="Admin email"
                     onChange={(e) => setEmail(e.target.value)} />
              <input style={styles.input} type="password" value={password} placeholder="Temporary password (min 8)"
                     onChange={(e) => setPassword(e.target.value)} />
            </>
          )}
          <button style={styles.button} disabled={busy || (status.needsAdminPassword && password.length < 8)}
                  onClick={retry}>
            {busy ? 'Retrying…' : 'Retry setup'}
          </button>
        </div>
      )}
    </div>
  )
}

const styles: Record<string, React.CSSProperties> = {
  panel:  { background: '#f8fafc', borderRadius: 8, padding: '14px 18px', fontSize: 13, color: '#374151' },
  muted:  { color: '#94a3b8', fontWeight: 400 },
  steps:  { listStyle: 'none', padding: 0, margin: '0 0 10px', lineHeight: 1.8 },
  error:  { background: '#fef2f2', color: '#b91c1c', padding: '8px 12px', borderRadius: 6, marginBottom: 10 },
  retry:  { display: 'flex', gap: 8, alignItems: 'center', flexWrap: 'wrap' },
  input:  { padding: '7px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, width: 220 },
  button: { padding: '7px 14px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, fontWeight: 600, cursor: 'pointer' },
}
