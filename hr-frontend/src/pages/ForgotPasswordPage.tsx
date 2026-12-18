import { useState, type FormEvent } from 'react'
import { forgotPassword } from '../api/authApi'
import AuthCard, { authStyles as s } from '../components/AuthCard'

/** Asks for a reset link. The answer is the same whether or not the address has an account. */
export default function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [sent,  setSent]  = useState(false)
  const [busy,  setBusy]  = useState(false)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setBusy(true)
    try {
      await forgotPassword(email)
    } finally {
      setBusy(false)
      setSent(true)
    }
  }

  return (
    <AuthCard title="Forgot password">
      {sent ? (
        <div style={s.ok}>
          If an account exists for {email}, we have emailed a link to reset the password. The link works for one hour.
        </div>
      ) : (
        <form onSubmit={handleSubmit} style={s.form}>
          <p style={s.text}>Enter your email address and we will send you a link to choose a new password.</p>
          <label style={s.label} htmlFor="email">Email</label>
          <input id="email" style={s.input} type="email" required autoFocus value={email}
                 onChange={(e) => setEmail(e.target.value)} />
          <button style={s.btn} type="submit" disabled={busy}>{busy ? 'Sending…' : 'Send reset link'}</button>
        </form>
      )}
    </AuthCard>
  )
}
