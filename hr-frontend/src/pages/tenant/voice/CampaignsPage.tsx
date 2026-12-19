import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { apiError } from '../../../api/accountApi'
import { CAMPAIGN_COLOR, listCampaigns, type Campaign } from '../../../api/campaignApi'

/** The agency's AI calling campaigns with their progress. */
export default function CampaignsPage() {
  const [campaigns, setCampaigns] = useState<Campaign[] | null>(null)
  const [error, setError] = useState('')

  useEffect(() => { listCampaigns().then(setCampaigns).catch(e => setError(apiError(e, 'Could not load campaigns.'))) }, [])

  return (
    <div style={{ padding: '32px 40px', display: 'grid', gap: 16 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <h2 style={{ margin: 0, fontSize: 24, color: '#1e293b' }}>Campaigns</h2>
        <Link to="/tenant/voice/campaigns/new" style={primary}>New campaign</Link>
      </div>
      {error && <div style={{ color: '#b91c1c', fontSize: 13 }}>{error}</div>}
      {campaigns && campaigns.length === 0 && (
        <p style={{ color: '#64748b', fontSize: 14 }}>No campaigns yet. Pick leads on the Leads page or start a new campaign from a filter.</p>
      )}
      {campaigns && campaigns.length > 0 && (
        <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: 13, background: '#fff', borderRadius: 10 }}>
          <thead><tr>{['Name', 'Status', 'Progress', 'Reached', 'Created'].map(h => <th key={h} style={th}>{h}</th>)}</tr></thead>
          <tbody>
            {campaigns.map(c => {
              const finished = c.counts.done + c.counts.skipped + c.counts.exhausted
              return (
                <tr key={c.id} style={{ borderTop: '1px solid #f1f5f9' }}>
                  <td style={td}><Link to={`/tenant/voice/campaigns/${c.id}`} style={{ color: '#3b82f6' }}>{c.name}</Link></td>
                  <td style={td}><span style={{ color: CAMPAIGN_COLOR[c.status], fontWeight: 600 }}>{c.status.toLowerCase()}</span></td>
                  <td style={td}>{finished} of {c.counts.total}</td>
                  <td style={td}>{c.counts.done}</td>
                  <td style={td}>{new Date(c.createdAt).toLocaleDateString()}</td>
                </tr>
              )
            })}
          </tbody>
        </table>
      )}
    </div>
  )
}

const primary: React.CSSProperties = { padding: '8px 14px', background: '#4f46e5', color: '#fff', borderRadius: 6, fontSize: 13, textDecoration: 'none' }
const th: React.CSSProperties = { padding: '10px', background: '#f8fafc', fontSize: 11, fontWeight: 700, color: '#64748b', textTransform: 'uppercase', textAlign: 'left' }
const td: React.CSSProperties = { padding: '10px' }
