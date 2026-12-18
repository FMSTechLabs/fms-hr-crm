import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { READ_ONLY_EVENT } from '../api/axios'

/**
 * Shown once the server refuses a change because the subscription is read-only (unpaid or ended). Data can still be
 * read; paying on the Billing page restores changes.
 */
export default function ReadOnlyBanner() {
  const [message, setMessage] = useState<string | null>(null)
  useEffect(() => {
    const show = (e: Event) => setMessage((e as CustomEvent<string>).detail || 'Your account is read-only.')
    window.addEventListener(READ_ONLY_EVENT, show)
    return () => window.removeEventListener(READ_ONLY_EVENT, show)
  }, [])
  if (!message) return null
  return (
    <div style={{ background: '#fee2e2', color: '#991b1b', padding: '10px 40px', fontSize: 13, display: 'flex', gap: 12, alignItems: 'center' }}>
      <span>{message}</span>
      <Link to="/tenant/billing" style={{ color: '#991b1b', fontWeight: 600 }}>Go to Billing</Link>
    </div>
  )
}
