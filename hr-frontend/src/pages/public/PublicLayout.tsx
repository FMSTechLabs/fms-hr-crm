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

export const publicStyles: Record<string, React.CSSProperties> = {
  section: { maxWidth: 1080, margin: '0 auto', padding: '48px 24px' },
  h1: { fontSize: 40, lineHeight: 1.15, margin: '0 0 16px', color: '#0f172a' },
  h2: { fontSize: 28, margin: '0 0 12px', color: '#0f172a' },
  lead: { fontSize: 18, color: '#475569', lineHeight: 1.6, margin: '0 0 24px', maxWidth: 680 },
  primary: { display: 'inline-block', background: '#2563eb', color: '#fff', padding: '12px 22px', borderRadius: 8,
             textDecoration: 'none', fontWeight: 600, border: 'none', fontSize: 15, cursor: 'pointer' },
  secondary: { display: 'inline-block', background: '#fff', color: '#1e293b', padding: '12px 22px', borderRadius: 8,
               textDecoration: 'none', fontWeight: 600, border: '1px solid #cbd5e1', fontSize: 15 },
  grid: { display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))', gap: 20 },
  card: { background: '#fff', borderRadius: 12, padding: 24, border: '1px solid #e2e8f0' },
  muted: { color: '#64748b', fontSize: 14, lineHeight: 1.6 },
  prose: { maxWidth: 760, margin: '0 auto', padding: '48px 24px', color: '#334155', lineHeight: 1.7, fontSize: 15 },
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
