import { useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'

export default function LoginPage() {
  const { login } = useAuth()
  const navigate   = useNavigate()
  const notice     = (useLocation().state as { message?: string } | null)?.message
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error,    setError]    = useState('')
  const [loading,  setLoading]  = useState(false)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError('')
    setLoading(true)
    try {
      const { mustChangePassword, userType, choosesOrganisation } = await login(username, password)
      if (mustChangePassword) {
        navigate('/change-password')
      } else if (choosesOrganisation) {
        navigate('/choose-organisation')
      } else if (userType === 'PLATFORM') {
        navigate('/platform/dashboard')
      } else {
        navigate('/tenant/dashboard')
      }
    } catch (err: unknown) {
      const apiMessage = (err as { response?: { data?: { error?: string } } })
        ?.response?.data?.error
      setError(apiMessage ?? 'Invalid email or password.')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div style={styles.container}>
      <div style={styles.card}>
        <h1 style={styles.title}>HR CRM</h1>
        <p style={styles.subtitle}>Sign in to your account</p>
        {notice && !error && <div style={{ ...styles.alert, background: '#dcfce7', color: '#166534' }}>{notice}</div>}
        {error && <div style={styles.alert}>{error}</div>}
        <form onSubmit={handleSubmit} style={styles.form}>
          <label style={styles.label}>Email</label>
          <input
            style={styles.input}
            type="email"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            placeholder="you@example.com"
            required
            autoFocus
          />
          <label style={styles.label}>Password</label>
          <input
            style={styles.input}
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />
          <button style={styles.btn} type="submit" disabled={loading}>
            {loading ? 'Signing in…' : 'Sign In'}
          </button>
        </form>
        <a href="/forgot-password" style={styles.link}>
          Forgot password?
        </a>
        <p style={{ ...styles.link, color: '#64748b' }}>
          New to HR CRM? <Link to="/register" style={{ color: '#3b82f6', textDecoration: 'none' }}>Register your agency</Link>
        </p>
      </div>
    </div>
  )
}

const styles: Record<string, React.CSSProperties> = {
  container: {
    minHeight: '100vh',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    background: '#f1f5f9',
  },
  card: {
    background: '#fff',
    borderRadius: 12,
    padding: '40px 36px',
    width: 360,
    boxShadow: '0 4px 24px rgba(0,0,0,0.08)',
  },
  title: { margin: '0 0 4px', fontSize: 28, fontWeight: 700, color: '#1e293b' },
  subtitle: { margin: '0 0 24px', color: '#64748b', fontSize: 14 },
  alert: {
    background: '#fef2f2',
    border: '1px solid #fca5a5',
    color: '#b91c1c',
    padding: '10px 14px',
    borderRadius: 6,
    marginBottom: 16,
    fontSize: 14,
  },
  form: { display: 'flex', flexDirection: 'column', gap: 12 },
  label: { fontSize: 13, fontWeight: 500, color: '#374151' },
  input: {
    padding: '10px 12px',
    border: '1px solid #d1d5db',
    borderRadius: 6,
    fontSize: 14,
    outline: 'none',
  },
  btn: {
    marginTop: 8,
    padding: '12px',
    background: '#3b82f6',
    color: '#fff',
    border: 'none',
    borderRadius: 6,
    fontSize: 15,
    fontWeight: 600,
    cursor: 'pointer',
  },
  link: {
    display: 'block',
    textAlign: 'center',
    marginTop: 16,
    color: '#3b82f6',
    fontSize: 13,
    textDecoration: 'none',
  },
}
