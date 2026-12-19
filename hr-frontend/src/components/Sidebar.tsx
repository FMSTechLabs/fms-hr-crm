import { NavLink, Link } from 'react-router-dom'
import { useUnreadCount } from '../api/inboxApi'
import { useAuth } from '../context/AuthContext'
import { useAccess } from '../auth/AccessContext'
import { readableRole } from '../auth/roles'

interface NavItem { to: string; label: string; section: string | null; permission?: string; anyOf?: string[] }

/** Platform screens by staff role (the server checks permissions on every call). */
const PLATFORM_LINKS: (NavItem & { roles?: string[] })[] = [
  { to: '/platform/dashboard',     label: 'Dashboard',     section: null },
  { to: '/platform/tenants',       label: 'Tenants',       section: null },
  { to: '/platform/subscriptions', label: 'Subscriptions', section: null, roles: ['PLATFORM_ADMIN', 'PLATFORM_FINANCE'] },
  { to: '/platform/plans',         label: 'Plans',         section: null, roles: ['PLATFORM_ADMIN', 'PLATFORM_FINANCE'] },
  { to: '/platform/billing',       label: 'Billing',       section: null, roles: ['PLATFORM_ADMIN', 'PLATFORM_FINANCE'] },
  { to: '/platform/billing/settings', label: 'Billing settings', section: null, roles: ['PLATFORM_ADMIN', 'PLATFORM_FINANCE'] },
  { to: '/platform/audit',         label: 'Audit Logs',    section: null, roles: ['PLATFORM_ADMIN', 'PLATFORM_SUPPORT'] },
  { to: '/platform/support',       label: 'Support',       section: null, roles: ['PLATFORM_ADMIN', 'PLATFORM_SUPPORT'] },
  { to: '/platform/requests',      label: 'Customer requests', section: null, roles: ['PLATFORM_ADMIN', 'PLATFORM_SUPPORT'] },
  { to: '/platform/emails',        label: 'Email delivery', section: null, roles: ['PLATFORM_ADMIN', 'PLATFORM_SUPPORT'] },
]

/** Tenant screens, each shown only with the permission its page needs. */
const TENANT_LINKS: NavItem[] = [
  { to: '/tenant/dashboard',       label: 'Dashboard',           section: null },
  { to: '/tenant/leads',           label: 'Leads',               section: null, permission: 'LEADS_VIEW' },
  { to: '/tenant/clients',         label: 'Clients',             section: null, permission: 'CLIENTS_VIEW' },
  { to: '/tenant/properties',      label: 'Properties',          section: null, permission: 'PROPERTIES_VIEW' },
  { to: '/tenant/appointments',    label: 'Appointments',        section: null, permission: 'APPOINTMENTS_VIEW' },
  { to: '/tenant/deals',           label: 'Deals',               section: null, permission: 'DEALS_VIEW' },
  { to: '/tenant/tasks',           label: 'Tasks',               section: null, permission: 'TASKS_VIEW' },
  { to: '/tenant/reports',         label: 'Reports',             section: null, permission: 'REPORTS_VIEW' },
  { to: '/tenant/voice/dashboard', label: 'AI Dashboard',        section: 'AI Calling Centre', permission: 'AI_CALLS_VIEW' },
  { to: '/tenant/voice/calls',     label: 'Call History',        section: 'AI Calling Centre', permission: 'AI_CALLS_VIEW' },
  { to: '/tenant/voice/campaigns', label: 'Campaigns',          section: 'AI Calling Centre', permission: 'AI_SETTINGS_MANAGE' },
  { to: '/tenant/voice/providers', label: 'Providers & Pricing', section: 'AI Calling Centre', permission: 'AI_SETTINGS_MANAGE' },
  { to: '/tenant/voice/compliance', label: 'Calling rules',      section: 'AI Calling Centre', permission: 'AI_SETTINGS_MANAGE' },
  { to: '/tenant/admin/users',     label: 'Users',               section: 'Admin', permission: 'USERS_VIEW' },
  { to: '/tenant/admin/teams',     label: 'Teams',               section: 'Admin', permission: 'TEAMS_MANAGE' },
  { to: '/tenant/admin/roles',     label: 'Roles',               section: 'Admin', permission: 'ROLES_MANAGE' },
  { to: '/tenant/admin/settings',  label: 'Settings',            section: 'Admin', permission: 'COMPANY_SETTINGS_MANAGE' },
  { to: '/tenant/account',         label: 'Account',             section: 'Admin',
    anyOf: ['BILLING_VIEW', 'COMPANY_SETTINGS_MANAGE'] },
  { to: '/tenant/billing',         label: 'Billing',             section: 'Admin', permission: 'BILLING_VIEW' },
]

/** "My Leads" for someone who sees only their own records, "Team Leads" for a team's. */
const scoped = (label: string, scope?: string) =>
  scope === 'OWN' ? `My ${label}` : scope === 'TEAM' ? `Team ${label}` : label

const SCOPED = new Set(['Leads', 'Clients', 'Properties', 'Deals', 'Tasks'])

export default function Sidebar() {
  const { user, memberships, logout } = useAuth()
  const unread = useUnreadCount()
  const { access, can } = useAccess()

  const links: NavItem[] = (() => {
    if (user?.userType === 'PLATFORM') {
      return PLATFORM_LINKS.filter((l) => !l.roles || l.roles.includes(user.role))
    }
    if (!access) return TENANT_LINKS.filter((l) => !l.permission && !l.anyOf)
    return TENANT_LINKS
      .filter((l) => (!l.permission || can(l.permission)) && (!l.anyOf || l.anyOf.some(can)))
      .map((l) => (SCOPED.has(l.label) ? { ...l, label: scoped(l.label, access.dataScope) } : l))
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
      <Link to="/notifications" style={{ ...styles.link, color: '#cbd5e1', display: 'flex', alignItems: 'center', gap: 8, marginBottom: 8 }} aria-label={`Notifications, ${unread} unread`}>
        Notifications
        {unread > 0 && <span style={{ background: '#ef4444', color: '#fff', borderRadius: 10, padding: '0 7px', fontSize: 11, fontWeight: 700 }}>{unread > 99 ? '99+' : unread}</span>}
      </Link>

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
                end={links.some(o => o.to.startsWith(l.to + '/'))}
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
            <span style={styles.userRole}>{readableRole(user.role)}</span>
          </div>
          <Link to="/account/security" style={styles.changePwd}>Account security</Link>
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
