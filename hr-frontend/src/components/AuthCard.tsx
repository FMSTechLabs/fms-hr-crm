import type { ReactNode } from 'react'

/** The centred card used by the signed-out pages (forgot/reset password, verify email). */
export default function AuthCard({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div style={authStyles.container}>
      <div style={authStyles.card}>
        <h1 style={authStyles.title}>{title}</h1>
        {children}
        <a href="/login" style={authStyles.link}>Back to sign in</a>
      </div>
    </div>
  )
}

export const authStyles: Record<string, React.CSSProperties> = {
  container: { minHeight: '100vh', display: 'flex', alignItems: 'center', justifyContent: 'center', background: '#f1f5f9' },
  card:      { background: '#fff', borderRadius: 12, padding: '40px 36px', width: 380, boxShadow: '0 4px 24px rgba(0,0,0,0.08)' },
  title:     { margin: '0 0 12px', fontSize: 24, fontWeight: 700, color: '#1e293b' },
  text:      { margin: '0 0 18px', color: '#64748b', fontSize: 14, lineHeight: 1.5 },
  alert:     { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '10px 14px', borderRadius: 6, marginBottom: 16, fontSize: 14 },
  ok:        { background: '#dcfce7', color: '#166534', padding: '10px 14px', borderRadius: 6, marginBottom: 16, fontSize: 14 },
  form:      { display: 'flex', flexDirection: 'column', gap: 12 },
  label:     { fontSize: 13, fontWeight: 500, color: '#374151' },
  input:     { padding: '10px 12px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 14, outline: 'none' },
  btn:       { marginTop: 8, padding: 12, background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 15, fontWeight: 600, cursor: 'pointer' },
  link:      { display: 'block', textAlign: 'center', marginTop: 16, color: '#3b82f6', fontSize: 13, textDecoration: 'none' },
}

/** The token after "#token=" in an emailed link (kept out of server logs). */
export const linkToken = () => new URLSearchParams(window.location.hash.slice(1)).get('token') ?? ''

/** The auth module's error message, or a fallback. */
export const apiError = (err: unknown, fallback: string) =>
  (err as { response?: { data?: { error?: string } } })?.response?.data?.error ?? fallback

/** Rules the server checks too; shown under password fields. */
export const PASSWORD_HINT = 'At least 8 characters, with a letter and a digit. Not a recently used password.'
