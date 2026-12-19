import { useState } from 'react'
import { sendVerificationEmail } from '../api/authApi'
import { apiError } from './AuthCard'

/** Shown to a signed-in user whose email address is not confirmed yet. */
export default function VerifyEmailBanner() {
  const [message, setMessage] = useState('')

  const send = async () => {
    try {
      await sendVerificationEmail()
      setMessage('We sent you a confirmation link. Check your inbox.')
    } catch (err: unknown) {
      setMessage(apiError(err, 'Could not send the email. Try again later.'))
    }
  }

  return (
    <div style={{ background: '#fef3c7', color: '#92400e', padding: '10px 40px', fontSize: 13, display: 'flex', gap: 12, alignItems: 'center' }}>
      <span>{message || 'Please confirm your email address.'}</span>
      {!message && (
        <button onClick={send} style={{ background: 'none', border: '1px solid #92400e', color: '#92400e', borderRadius: 6, padding: '3px 10px', cursor: 'pointer', fontSize: 12 }}>
          Send confirmation email
        </button>
      )}
    </div>
  )
}
