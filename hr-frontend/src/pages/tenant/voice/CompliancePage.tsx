import { useEffect, useState } from 'react'
import { apiError } from '../../../api/accountApi'
import {
  addDoNotCall, getCallingRules, getDoNotCall, removeDoNotCall, saveCallingRules,
  type CallingRules, type SuppressedNumber, type SuppressionReason,
} from '../../../api/complianceApi'

const DAYS = ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN']
const REASON: Record<SuppressionReason, string> = {
  OPT_OUT: 'Asked not to be called', DND: 'On the national DND register', INVALID_NUMBER: 'Invalid number', MANUAL: 'Added by the agency',
}

/** Calling hours, how long recordings and transcripts are kept, and the numbers AI must never call. */
export default function CompliancePage() {
  const [rules, setRules] = useState<CallingRules | null>(null)
  const [numbers, setNumbers] = useState<SuppressedNumber[]>([])
  const [phone, setPhone] = useState('')
  const [reason, setReason] = useState<SuppressionReason>('DND')
  const [note, setNote] = useState('')
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')

  const loadNumbers = () => getDoNotCall().then(setNumbers).catch(e => setError(apiError(e, 'Could not load the list.')))
  useEffect(() => {
    getCallingRules().then(setRules).catch(e => setError(apiError(e, 'Could not load the calling rules.')))
    loadNumbers()
  }, [])

  const save = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!rules) return
    setError(''); setMessage('')
    try {
      setRules(await saveCallingRules(rules))
      setMessage('Saved.')
    } catch (err) {
      setError(apiError(err, 'Could not save the calling rules.'))
    }
  }

  const add = async (e: React.FormEvent) => {
    e.preventDefault()
    setError(''); setMessage('')
    try {
      await addDoNotCall(phone, reason, note)
      setPhone(''); setNote('')
      loadNumbers()
    } catch (err) {
      setError(apiError(err, 'Could not add the number.'))
    }
  }

  const remove = async (n: SuppressedNumber) => {
    if (!window.confirm(`Allow AI calls to ${n.phone} again?`)) return
    try { await removeDoNotCall(n.id); loadNumbers() } catch (err) { setError(apiError(err, 'Could not remove the number.')) }
  }

  const days = (value: string) => setRules(r => r && ({
    ...r, callingDays: r.callingDays.includes(value) ? r.callingDays.filter(d => d !== value) : [...r.callingDays, value],
  }))
  const retention = (v: string) => (v === '' ? null : Number(v))

  return (
    <div style={{ padding: '32px 40px', display: 'grid', gap: 16, maxWidth: 900 }}>
      <h2 style={{ margin: 0, fontSize: 24, color: '#1e293b' }}>Calling rules</h2>
      {error && <div style={{ color: '#b91c1c', fontSize: 13 }}>{error}</div>}
      {message && <div style={{ color: '#15803d', fontSize: 13 }}>{message}</div>}

      {rules && (
        <form onSubmit={save} style={card}>
          <h3 style={title}>When AI may call</h3>
          <p style={hint}>
            Times are in your agency's time zone ({rules.timeZone}). India allows telemarketing calls from 9 AM to 9 PM.
            {!rules.saved && ' These are the default hours until you save your own.'} Same start and end means all day.
          </p>
          <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap' }}>
            <label style={label}>From<input type="time" style={input} value={rules.windowStart} onChange={e => setRules({ ...rules, windowStart: e.target.value })} required /></label>
            <label style={label}>Until<input type="time" style={input} value={rules.windowEnd} onChange={e => setRules({ ...rules, windowEnd: e.target.value })} required /></label>
          </div>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            {DAYS.map(d => (
              <label key={d} style={{ ...chip, background: rules.callingDays.includes(d) ? '#e0e7ff' : '#fff' }}>
                <input type="checkbox" checked={rules.callingDays.includes(d)} onChange={() => days(d)} style={{ marginRight: 4 }} />
                {d.charAt(0) + d.slice(1).toLowerCase()}
              </label>
            ))}
          </div>
          <h3 style={title}>How long to keep</h3>
          <p style={hint}>Leave empty to keep them. Calls, outcomes and costs are always kept.</p>
          <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap' }}>
            <label style={label}>Recordings (days)<input type="number" min={1} max={3650} style={input} value={rules.recordingRetentionDays ?? ''} onChange={e => setRules({ ...rules, recordingRetentionDays: retention(e.target.value) })} /></label>
            <label style={label}>Transcripts (days)<input type="number" min={1} max={3650} style={input} value={rules.transcriptRetentionDays ?? ''} onChange={e => setRules({ ...rules, transcriptRetentionDays: retention(e.target.value) })} /></label>
          </div>
          <button type="submit" style={primary}>Save calling rules</button>
        </form>
      )}

      <section style={card}>
        <h3 style={title}>Do-not-call list</h3>
        <p style={hint}>AI never calls these numbers. People who opt out on a call are added automatically.</p>
        <form onSubmit={add} style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'end' }}>
          <label style={label}>Phone<input style={input} value={phone} onChange={e => setPhone(e.target.value)} placeholder="+91 98765 43210" required /></label>
          <label style={label}>Reason
            <select style={input} value={reason} onChange={e => setReason(e.target.value as SuppressionReason)}>
              {(['DND', 'OPT_OUT', 'MANUAL'] as SuppressionReason[]).map(r => <option key={r} value={r}>{REASON[r]}</option>)}
            </select>
          </label>
          <label style={label}>Note<input style={input} value={note} onChange={e => setNote(e.target.value)} maxLength={500} /></label>
          <button type="submit" style={primary}>Add number</button>
        </form>
        {numbers.length === 0 ? <p style={hint}>No numbers yet.</p> : (
          <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: 13 }}>
            <thead><tr>{['Phone', 'Reason', 'Note', 'Added', ''].map(h => <th key={h} style={th}>{h}</th>)}</tr></thead>
            <tbody>
              {numbers.map(n => (
                <tr key={n.id} style={{ borderTop: '1px solid #f1f5f9' }}>
                  <td style={td}>{n.phone}</td>
                  <td style={td}>{REASON[n.reason]}</td>
                  <td style={td}>{n.note}</td>
                  <td style={td}>{new Date(n.createdAt).toLocaleDateString()}</td>
                  <td style={{ ...td, textAlign: 'right' }}>
                    <button style={{ background: 'none', border: 'none', color: '#b91c1c', cursor: 'pointer', fontSize: 13 }} onClick={() => remove(n)}>Remove</button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </div>
  )
}

const card: React.CSSProperties = { background: '#fff', borderRadius: 10, padding: 20, boxShadow: '0 1px 6px rgba(0,0,0,0.06)', display: 'grid', gap: 12 }
const title: React.CSSProperties = { margin: 0, fontSize: 16, color: '#1e293b' }
const hint: React.CSSProperties = { margin: 0, fontSize: 13, color: '#64748b' }
const label: React.CSSProperties = { display: 'grid', gap: 4, fontSize: 12, fontWeight: 600, color: '#64748b' }
const input: React.CSSProperties = { padding: '7px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13 }
const chip: React.CSSProperties = { padding: '5px 10px', border: '1px solid #cbd5e1', borderRadius: 16, fontSize: 13, cursor: 'pointer' }
const primary: React.CSSProperties = { justifySelf: 'start', padding: '8px 14px', background: '#4f46e5', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, cursor: 'pointer' }
const th: React.CSSProperties = { padding: '8px 10px', background: '#f8fafc', fontSize: 11, fontWeight: 700, color: '#64748b', textTransform: 'uppercase', textAlign: 'left' }
const td: React.CSSProperties = { padding: '8px 10px' }
