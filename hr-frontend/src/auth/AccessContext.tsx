import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { useAuth } from '../context/AuthContext'
import { getMyAccess, type MyAccess } from '../api/tenantApi'

interface AccessValue {
  /** Null until loaded, and for platform staff. */
  access: MyAccess | null
  /** Whether the signed-in tenant user has this permission. Screens use it to hide what the server would refuse. */
  can: (permission: string) => boolean
}

const AccessContext = createContext<AccessValue>({ access: null, can: () => false })

/** Loads the signed-in tenant user's permissions again whenever they sign in or switch organisation. */
export function AccessProvider({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  const [access, setAccess] = useState<MyAccess | null>(null)
  const key = user?.userType === 'TENANT' ? `${user.id}:${user.tenantId}:${user.role}` : null

  useEffect(() => {
    if (!key) return
    let live = true
    getMyAccess().then((a) => { if (live) setAccess(a) }).catch(() => { if (live) setAccess(null) })
    return () => { live = false }
  }, [key])

  const current = key ? access : null
  const can = (permission: string) => current?.permissions.includes(permission) ?? false
  return <AccessContext.Provider value={{ access: current, can }}>{children}</AccessContext.Provider>
}

export function useAccess() {
  return useContext(AccessContext)
}
