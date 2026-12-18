/**
 * Login roles (the `role` in the access token) and what the screens do with them.
 * The server checks permissions on every call; these helpers only decide what to show.
 */
export type LoginRole =
  | 'PLATFORM_ADMIN' | 'PLATFORM_SUPPORT' | 'PLATFORM_FINANCE' | 'PLATFORM_VIEWER'
  | 'TENANT_OWNER' | 'TENANT_ADMIN' | 'SALES_MANAGER' | 'SALES_AGENT' | 'FINANCE_USER' | 'TENANT_VIEWER'

/** Owners and admins manage the organisation and see every record. */
export const managesTenant = (role?: string) => role === 'TENANT_OWNER' || role === 'TENANT_ADMIN'

/** Viewers and finance users read CRM records but never change them. */
export const isReadOnly = (role?: string) => role === 'TENANT_VIEWER' || role === 'FINANCE_USER'

/** "SALES_AGENT" → "Sales Agent". */
export const readableRole = (role: string) =>
  role.split('_').map((w) => w.charAt(0) + w.slice(1).toLowerCase()).join(' ')
