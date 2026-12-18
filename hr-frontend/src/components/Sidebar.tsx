import { NavLink, Link } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { managesTenant } from '../auth/roles'

const PLATFORM_LINKS = [
  { to: '/platform/dashboard',     label: 'Dashboard' },
  { to: '/platform/tenants',       label: 'Tenants' },
  { to: '/platform/subscriptions', label: 'Subscriptions' },
  { to: '/platform/audit',         label: 'Audit Logs' },
  { to: '/platform/support',       label: 'Support' },
]

const TENANT_ADMIN_LINKS = [
  { to: '/tenant/dashboard',       label: 'Dashboard',    section: null },
  { to: '/tenant/leads',           label: 'Leads',        section: null },
  { to: '/tenant/clients',         label: 'Clients',      section: null },
  { to: '/tenant/properties',      label: 'Properties',   section: null },
  { to: '/tenant/appointments',    label: 'Appointments', section: null },
  { to: '/tenant/deals',           label: 'Deals',        section: null },
  { to: '/tenant/tasks',           label: 'Tasks',        section: null },
  { to: '/tenant/voice/calls',     label: 'Call History', section: 'AI Calling Centre' },
  { to: '/tenant/voice/providers', label: 'Providers & Pricing', section: 'AI Calling Centre' },
  { to: '/tenant/admin/users',     label: 'Users',        section: 'Admin' },
  { to: '/tenant/admin/teams',     label: 'Teams',        section: 'Admin' },
  { to: '/tenant/admin/settings',  label: 'Settings',     section: 'Admin' },
]

const SALES_AGENT_LINKS = [
  { to: '/tenant/dashboard',    label: 'Dashboard',    section: null },
  { to: '/tenant/leads',        label: 'My Leads',     section: null },
  { to: '/tenant/clients',      label: 'My Clients',   section: null },
  { to: '/tenant/properties',   label: 'My Properties',section: null },
  { to: '/tenant/appointments', label: 'Appointments', section: null },
  { to: '/tenant/deals',        label: 'My Deals',     section: null },
  { to: '/tenant/tasks',        label: 'My Tasks',     section: null },
  { to: '/tenant/voice/calls',  label: 'My AI Calls',  section: 'AI Calling Centre' },
]

const FINANCE_LINKS = [
  { to: '/tenant/dashboard',   label: 'Dashboard',  section: null },
  { to: '/tenant/deals',       label: 'Deals',      section: null },
]

const TENANT_VIEWER_LINKS = [
  { to: '/tenant/dashboard',   label: 'Dashboard',  section: null },
  { to: '/tenant/leads',       label: 'Leads',      section: null },
  { to: '/tenant/clients',     label: 'Clients',    section: null },
  { to: '/tenant/properties',  label: 'Properties', section: null },
  { to: '/tenant/deals',       label: 'Deals',      section: null },
]

export default function Sidebar() {
  const { user, memberships, logout } = useAuth()

  const links = (() => {
    if (user?.userType === 'PLATFORM') return PLATFORM_LINKS.map((l) => ({ ...l, section: null }))
    if (managesTenant(user?.role)) return TENANT_ADMIN_LINKS
    if (user?.role === 'FINANCE_USER') return FINANCE_LINKS
    if (user?.role === 'TENANT_VIEWER') return TENANT_VIEWER_LINKS
    if (user?.role === 'SALES_MANAGER') return SALES_AGENT_LINKS.map((l) => ({ ...l, label: l.label.replace('My ', 'Team ') }))
    return SALES_AGENT_LINKS
  })()

  let lastSection: string | null | undefined = undefined

  return (
    <aside style={styles.sidebar}>
      <div style={styles.brand}>
        HR CRM
        {user?.userType === 'PLATFORM' && (
          <span style={styles.platformBadge}>Platform</span>
        )}
      </div>

      {user?.userType === 'TENANT' && user.tenantName && (
        <div style={styles.tenantName}>{user.tenantName}</div>
      )}
      {memberships.length > 1 && (
        <Link to="/choose-organisation" style={styles.changePwd}>Switch organisation</Link>
      )}

      <nav style={styles.nav}>
        {links.map((l) => {
          const showDivider = l.section !== null && l.section !== lastSection
          lastSection = l.section ?? lastSection
          return (
            <div key={l.to}>
              {showDivider && (
                <div style={styles.sectionLabel}>{l.section}</div>
              )}
              <NavLink
                to={l.to}
                style={({ isActive }) => ({
                  ...styles.link,
                  background: isActive ? '#3b82f6' : 'transparent',
                  color: isActive ? '#fff' : '#cbd5e1',
                })}
              >
                {l.label}
              </NavLink>
            </div>
          )
        })}
      </nav>

      {user && (
        <div style={styles.footer}>
          <div style={styles.userInfo}>
            <span style={styles.userName}>{user.name}</span>
            <span style={styles.userRole}>{user.role.replace(/_/g, ' ')}</span>
          </div>
          <Link to="/change-password" style={styles.changePwd}>Change password</Link>
          <button style={styles.logoutBtn} onClick={logout}>
            Logout
          </button>
        </div>
      )}
    </aside>
  )
}

const styles: Record<string, React.CSSProperties> = {
  sidebar: {
    width: 220,
    minHeight: '100vh',
    background: '#1e293b',
    display: 'flex',
    flexDirection: 'column',
    padding: '24px 0',
    flexShrink: 0,
  },
  brand: {
    color: '#fff',
    fontSize: 20,
    fontWeight: 700,
    padding: '0 20px 8px',
    letterSpacing: 1,
    display: 'flex',
    alignItems: 'center',
    gap: 8,
  },
  platformBadge: {
    fontSize: 10,
    fontWeight: 600,
    background: '#7c3aed',
    color: '#fff',
    padding: '2px 6px',
    borderRadius: 4,
    letterSpacing: 0.5,
  },
  tenantName: {
    color: '#64748b',
    fontSize: 12,
    padding: '0 20px 16px',
    fontWeight: 500,
    whiteSpace: 'nowrap',
    overflow: 'hidden',
    textOverflow: 'ellipsis',
  },
  nav: {
    display: 'flex',
    flexDirection: 'column',
    gap: 1,
    flex: 1,
    overflowY: 'auto',
  },
  sectionLabel: {
    fontSize: 10,
    fontWeight: 700,
    color: '#475569',
    textTransform: 'uppercase',
    letterSpacing: 1,
    padding: '12px 20px 4px',
  },
  link: {
    display: 'block',
    padding: '9px 20px',
    textDecoration: 'none',
    borderRadius: 6,
    margin: '0 8px',
    fontSize: 13,
    fontWeight: 500,
    transition: 'background 0.15s',
  },
  footer: {
    padding: '16px 20px',
    borderTop: '1px solid #334155',
    display: 'flex',
    flexDirection: 'column',
    gap: 8,
  },
  userInfo: {
    display: 'flex',
    flexDirection: 'column',
    gap: 2,
  },
  userName: {
    color: '#e2e8f0',
    fontSize: 13,
    fontWeight: 500,
  },
  userRole: {
    color: '#64748b',
    fontSize: 11,
    textTransform: 'capitalize',
  },
  changePwd: {
    color: '#94a3b8',
    fontSize: 12,
    textDecoration: 'none',
  },
  logoutBtn: {
    background: 'none',
    border: '1px solid #475569',
    color: '#94a3b8',
    padding: '6px 12px',
    borderRadius: 4,
    cursor: 'pointer',
    fontSize: 12,
  },
}
