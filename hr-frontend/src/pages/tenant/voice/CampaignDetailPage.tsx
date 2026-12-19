import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { apiError } from '../../../api/accountApi'
import { CAMPAIGN_COLOR, controlCampaign, getCampaign, getCampaignLeads, type Campaign, type CampaignLead } from '../../../api/campaignApi'

/** One campaign: progress, controls and every lead with its attempts. Refreshes every 10 seconds while running. */
export default function CampaignDetailPage() {
  const { id = '' } = useParams()
  const [campaign, setCampaign] = useState<Campaign | null>(null)
  const [leads, setLeads] = useState<CampaignLead[]>([])
  const [error, setError] = useState('')

  const load = useCallback(() => {
    getCampaign(id).then(setCampaign).catch(e => setError(apiError(e, 'Could not load the campaign.')))
    getCampaignLeads(id).then(setLeads).catch(() => {})
  }, [id])
  useEffect(load, [load])
  useEffect(() => {
    if (campaign?.status !== 'RUNNING') return
    const t = setInterval(load, 10000)
    return () => clearInterval(t)
  }, [campaign?.status, load])

  const act = (action: 'start' | 'pause' | 'resume' | 'stop') => {
    if (action === 'stop' && !window.confirm('Stop this campaign for good? Calls under way finish normally.')) return
    setError('')
    controlCampaign(id, action).then(c => { setCampaign(c); load() }).catch(e => setError(apiError(e, 'Could not change the campaign.')))
  }

  if (!campaign) return <div style={{ padding: 40 }}>{error || 'Loading…'}</div>
  const c = campaign.counts
  return (
    <div style={{ padding: '32px 40px', display: 'grid', gap: 16 }}>
      <Link to="/tenant/voice/campaigns" style={{ fontSize: 13, color: '#3b82f6' }}>← Campaigns</Link>
      <div style={{ display: 'flex', gap: 12, alignItems: 'center', flexWrap: 'wrap' }}>
        <h2 style={{ margin: 0, fontSize: 24, color: '#1e293b' }}>{campaign.name}</h2>
        <span style={{ color: CAMPAIGN_COLOR[campaign.status], fontWeight: 700 }}>{campaign.status.toLowerCase()}</span>
        <span style={{ flex: 1 }} />
        {campaign.status === 'DRAFT' && <button style={primary} onClick={() => act('start')}>Start</button>}
        {campaign.status === 'RUNNING' && <button style={secondary} onClick={() => act('pause')}>Pause</button>}
        {campaign.status === 'PAUSED' && <button style={primary} onClick={() => act('resume')}>Resume</button>}
        {!['STOPPED', 'COMPLETED'].includes(campaign.status) && <button style={danger} onClick={() => act('stop')}>Stop</button>}
      </div>
      {error && <div style={{ color: '#b91c1c', fontSize: 13 }}>{error}</div>}
      {campaign.pausedReason && <div style={{ background: '#fef3c7', padding: 10, borderRadius: 6, fontSize: 13 }}>{campaign.pausedReason}</div>}
      <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
        {([['Leads', c.total], ['Waiting', c.pending], ['On a call', c.calling], ['Reached', c.done], ['Not reached', c.exhausted], ['Skipped', c.skipped]] as const).map(([k, v]) => (
          <div key={k} style={tile}><div style={{ fontSize: 22, fontWeight: 700 }}>{v}</div><div style={{ fontSize: 12, color: '#64748b' }}>{k}</div></div>
        ))}
      </div>
      <p style={{ margin: 0, fontSize: 13, color: '#64748b' }}>
        Up to {campaign.maxConcurrentCalls} calls at a time, {campaign.maxAttempts} attempts per lead, {campaign.retryAfterMinutes} minutes apart.
        {campaign.scheduledStartAt && ` Starts no earlier than ${new Date(campaign.scheduledStartAt).toLocaleString()}.`}
      </p>
      <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: 13, background: '#fff' }}>
        <thead><tr>{['Lead', 'Phone', 'Status', 'Attempts', 'Outcome', ''].map(h => <th key={h} style={th}>{h}</th>)}</tr></thead>
        <tbody>
          {leads.map(l => (
            <tr key={l.leadId} style={{ borderTop: '1px solid #f1f5f9' }}>
              <td style={td}><Link to={`/tenant/leads/${l.leadId}`} style={{ color: '#3b82f6' }}>{l.name}</Link></td>
              <td style={td}>{l.phone ?? '—'}</td>
              <td style={td}>{l.status.toLowerCase()}{l.skipReason ? `: ${l.skipReason}` : ''}
                {l.status === 'PENDING' && l.nextAttemptAt ? ` (next try ${new Date(l.nextAttemptAt).toLocaleTimeString()})` : ''}</td>
              <td style={td}>{l.attempts}</td>
              <td style={td}>{l.lastOutcome?.replace(/_/g, ' ').toLowerCase() ?? ''}</td>
              <td style={td}>{l.lastCallId && <Link to={`/tenant/voice/calls/${l.lastCallId}`} style={{ color: '#3b82f6' }}>Call</Link>}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

const tile: React.CSSProperties = { background: '#fff', borderRadius: 10, padding: '12px 18px', minWidth: 110, boxShadow: '0 1px 6px rgba(0,0,0,0.06)' }
const primary: React.CSSProperties = { padding: '8px 14px', background: '#4f46e5', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, cursor: 'pointer' }
const secondary: React.CSSProperties = { ...primary, background: '#fff', color: '#334155', border: '1px solid #cbd5e1' }
const danger: React.CSSProperties = { ...secondary, color: '#b91c1c' }
const th: React.CSSProperties = { padding: '10px', background: '#f8fafc', fontSize: 11, fontWeight: 700, color: '#64748b', textTransform: 'uppercase', textAlign: 'left' }
const td: React.CSSProperties = { padding: '10px' }
