import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { useAuth } from '../../context/AuthContext'

/** Header and footer of the public website. */
export default function PublicLayout({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  return (
    <div style={s.page}>
      <header style={s.header}>
        <div style={s.bar}>
          <Link to="/" style={s.brand}>HR CRM</Link>
          <nav style={s.nav}>
            <Link to="/features" style={s.navLink}>Features</Link>
            <Link to="/pricing" style={s.navLink}>Pricing</Link>
            {user
              ? <Link to="/" style={s.navButton}>Open the app</Link>
              : <>
                  <Link to="/login" style={s.navLink}>Sign in</Link>
                  <Link to="/register" style={s.navButton}>Start free trial</Link>
                </>}
          </nav>
        </div>
      </header>
      <main style={s.main}>{children}</main>
      <footer style={s.footer}>
        <div style={s.bar}>
          <span>© {new Date().getFullYear()} HR CRM</span>
          <span style={{ display: 'flex', gap: 16 }}>
            <Link to="/terms" style={s.footLink}>Terms</Link>
            <Link to="/privacy" style={s.footLink}>Privacy</Link>
          </span>
        </div>
      </footer>
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  page: { minHeight: '100vh', display: 'flex', flexDirection: 'column', background: '#f8fafc' },
  header: { background: '#fff', borderBottom: '1px solid #e2e8f0' },
  bar: { maxWidth: 1080, margin: '0 auto', padding: '14px 24px', display: 'flex', alignItems: 'center',
         justifyContent: 'space-between', gap: 16, flexWrap: 'wrap' },
  brand: { fontSize: 20, fontWeight: 800, color: '#1e293b', textDecoration: 'none' },
  nav: { display: 'flex', alignItems: 'center', gap: 20, flexWrap: 'wrap' },
  navLink: { color: '#334155', textDecoration: 'none', fontSize: 14, fontWeight: 500 },
  navButton: { background: '#2563eb', color: '#fff', textDecoration: 'none', fontSize: 14, fontWeight: 600,
               padding: '8px 14px', borderRadius: 6 },
  main: { flex: 1 },
  footer: { background: '#fff', borderTop: '1px solid #e2e8f0', color: '#64748b', fontSize: 13 },
  footLink: { color: '#64748b', textDecoration: 'none' },
}
