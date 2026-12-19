import { useEffect, useMemo, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { apiError } from '../../../api/accountApi'
import { createCampaign, previewCampaign, type CampaignFilter, type CampaignPreview } from '../../../api/campaignApi'
import type { LeadStatus } from '../../../api/tenantApi'

const STATUSES: LeadStatus[] = ['NEW', 'CONTACTED', 'QUALIFIED', 'PROPOSAL', 'NEGOTIATION']
const INTEREST = ['HOT', 'WARM', 'COLD']

/** Create a campaign from selected leads or a filter; the preview shows exactly who will be called. */
export default function NewCampaignPage() {
  const navigate = useNavigate()
  const picked = (useLocation().state as { leadIds?: string[] } | null)?.leadIds
  const [name, setName] = useState('')
  const [statuses, setStatuses] = useState<LeadStatus[]>([])
  const [interest, setInterest] = useState<string[]>([])
  const [source, setSource] = useState('')
  const [neverCalled, setNeverCalled] = useState(false)
  const [concurrency, setConcurrency] = useState(2)
  const [attempts, setAttempts] = useState(2)
  const [retry, setRetry] = useState(120)
  const [startAt, setStartAt] = useState('')
  const [preview, setPreview] = useState<CampaignPreview | null>(null)
  const [error, setError] = useState('')

  const filter: CampaignFilter = useMemo(() => picked?.length ? { leadIds: picked } : {
    statuses: statuses.length ? statuses : undefined, interestLevels: interest.length ? interest : undefined,
    source: source.trim() || undefined, neverCalled: neverCalled || undefined,
  }, [picked, statuses, interest, source, neverCalled])

  useEffect(() => {
    const t = setTimeout(() => previewCampaign(filter).then(setPreview).catch(e => setError(apiError(e, 'Could not preview.'))), 300)
    return () => clearTimeout(t)
  }, [filter])

  const toggle = <T,>(list: T[], value: T, set: (v: T[]) => void) =>
    set(list.includes(value) ? list.filter(v => v !== value) : [...list, value])

  const submit = async (e: React.FormEvent) => {
    e.preventDefault()
    setError('')
    try {
      const c = await createCampaign({
        name, filter, maxConcurrentCalls: concurrency, maxAttempts: attempts, retryAfterMinutes: retry,
        scheduledStartAt: startAt ? new Date(startAt).toISOString() : null,
      })
      navigate(`/tenant/voice/campaigns/${c.id}`)
    } catch (err) {
      setError(apiError(err, 'Could not create the campaign.'))
    }
  }

  return (
    <form onSubmit={submit} style={{ padding: '32px 40px', display: 'grid', gap: 16, maxWidth: 820 }}>
      <h2 style={{ margin: 0, fontSize: 24, color: '#1e293b' }}>New campaign</h2>
      {error && <div style={{ color: '#b91c1c', fontSize: 13 }}>{error}</div>}
      <section style={card}>
        <label style={label}>Name<input style={input} value={name} onChange={e => setName(e.target.value)} maxLength={150} required /></label>
        {picked?.length ? <p style={hint}>{picked.length} leads selected on the Leads page.</p> : (
          <>
            <div style={label}>Lead status
              <div style={row}>{STATUSES.map(st => (
                <label key={st} style={chip}><input type="checkbox" checked={statuses.includes(st)} onChange={() => toggle(statuses, st, setStatuses)} /> {st.toLowerCase()}</label>
              ))}</div>
            </div>
            <div style={label}>Interest from earlier calls
              <div style={row}>{INTEREST.map(i => (
                <label key={i} style={chip}><input type="checkbox" checked={interest.includes(i)} onChange={() => toggle(interest, i, setInterest)} /> {i.toLowerCase()}</label>
              ))}</div>
            </div>
            <div style={row}>
              <label style={label}>Source<input style={input} value={source} onChange={e => setSource(e.target.value)} placeholder="e.g. Website" /></label>
              <label style={{ ...chip, alignSelf: 'end' }}><input type="checkbox" checked={neverCalled} onChange={e => setNeverCalled(e.target.checked)} /> Only leads never called by AI</label>
            </div>
          </>
        )}
      </section>
      <section style={card}>
        <div style={row}>
          <label style={label}>Calls at the same time<input type="number" min={1} max={10} style={input} value={concurrency} onChange={e => setConcurrency(Number(e.target.value))} /></label>
          <label style={label}>Attempts per lead<input type="number" min={1} max={5} style={input} value={attempts} onChange={e => setAttempts(Number(e.target.value))} /></label>
          <label style={label}>Minutes between attempts<input type="number" min={15} max={1440} style={input} value={retry} onChange={e => setRetry(Number(e.target.value))} /></label>
          <label style={label}>Start no earlier than (optional)<input type="datetime-local" style={input} value={startAt} onChange={e => setStartAt(e.target.value)} /></label>
        </div>
        <p style={hint}>Calls are only placed inside your calling hours (Calling rules).</p>
      </section>
      {preview && (
        <section style={card}>
          <strong style={{ fontSize: 14 }}>{preview.callable} of {preview.matched} matching leads will be called</strong>
          {preview.skipped.length > 0 && (
            <ul style={{ margin: 0, paddingLeft: 18, fontSize: 13, color: '#64748b' }}>
              {preview.skipped.map(s => <li key={s.leadId}>{s.name}: {s.reason}</li>)}
            </ul>
          )}
        </section>
      )}
      <button type="submit" style={primary} disabled={!preview || preview.matched === 0}>Create as draft</button>
    </form>
  )
}

const card: React.CSSProperties = { background: '#fff', borderRadius: 10, padding: 20, boxShadow: '0 1px 6px rgba(0,0,0,0.06)', display: 'grid', gap: 12 }
const label: React.CSSProperties = { display: 'grid', gap: 4, fontSize: 12, fontWeight: 600, color: '#64748b' }
const input: React.CSSProperties = { padding: '7px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13 }
const row: React.CSSProperties = { display: 'flex', gap: 10, flexWrap: 'wrap' }
const chip: React.CSSProperties = { fontSize: 13, fontWeight: 400, color: '#334155', display: 'flex', gap: 4, alignItems: 'center' }
const hint: React.CSSProperties = { margin: 0, fontSize: 13, color: '#64748b' }
const primary: React.CSSProperties = { justifySelf: 'start', padding: '8px 14px', background: '#4f46e5', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, cursor: 'pointer' }
