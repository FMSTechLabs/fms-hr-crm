import { useEffect, useState } from 'react'
import { verifyEmail } from '../api/authApi'
import AuthCard, { apiError, authStyles as s, linkToken } from '../components/AuthCard'

/** Opened from a verification email; confirms the address straight away. */
export default function VerifyEmailPage() {
  const [state, setState] = useState<'working' | 'done' | string>('working')

  useEffect(() => {
    const token = linkToken()
    if (!token) {
      setState('This link is incomplete. Open it again from the email.')
      return
    }
    verifyEmail(token)
      .then(() => {
        window.history.replaceState(null, '', '/verify-email')
        setState('done')
      })
      .catch((err) => setState(apiError(err, 'This link could not be used.')))
  }, [])

  return (
    <AuthCard title="Confirm email">
      {state === 'working' && <p style={s.text}>Confirming your email address…</p>}
      {state === 'done' && <div style={s.ok}>Your email address is confirmed. Thank you.</div>}
      {state !== 'working' && state !== 'done' && <div style={s.alert}>{state}</div>}
    </AuthCard>
  )
}
