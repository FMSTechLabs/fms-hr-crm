import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { apiError } from '../../api/accountApi'
import { getClient, getLead, getProperty, getUsers, updateLead, type RecordType, type UserResponse } from '../../api/tenantApi'
import { useAccess } from '../../auth/AccessContext'
import { useAuth } from '../../context/AuthContext'
import ActivityPanel from '../../components/records/ActivityPanel'
import DocumentsPanel from '../../components/records/DocumentsPanel'
import LeadInsightPanel from '../../components/records/LeadInsightPanel'

const BACK: Record<RecordType, { to: string; label: string }> = {
  LEAD: { to: '/tenant/leads', label: 'Leads' },
  CLIENT: { to: '/tenant/clients', label: 'Clients' },
  PROPERTY: { to: '/tenant/properties', label: 'Properties' },
}

interface Shown {
  title: string; fields: [string, string | number | undefined | null][]; links: { to: string; label: string }[]
  action?: { label: string; run: () => Promise<unknown> }
}

/** One lead, client or property: its details and everything that happened to it. */
export default function RecordDetailPage({ type }: { type: RecordType }) {
  const { id = '' } = useParams()
  const { user } = useAuth()
  const { can } = useAccess()
  const role = user?.role ?? ''
  const [shown, setShown] = useState<Shown | null>(null)
  const [users, setUsers] = useState<UserResponse[]>([])
  const [error, setError] = useState('')
  const [reload, setReload] = useState(0)

  useEffect(() => { if (can('USERS_VIEW')) getUsers().then(setUsers).catch(() => {}) }, [can])

  useEffect(() => {
    setShown(null)
    setError('')
    const agent = (agentId?: string) => {
      if (!agentId) return 'Unassigned'
      if (agentId === user?.id) return 'You'
      const u = users.find(x => x.authUserId === agentId)
      return u ? `${u.firstName} ${u.lastName}` : 'A colleague'
    }
    const load = async (): Promise<Shown> => {
      if (type === 'LEAD') {
        const l = await getLead(id, role)
        return {
          title: `${l.firstName} ${l.lastName ?? ''}`.trim(),
          fields: [['Status', l.status.replace('_', ' ')], ['Email', l.email], ['Phone', l.phone], ['Source', l.source],
            ['Assigned to', agent(l.assignedAgentId)], ['Added', new Date(l.createdAt).toLocaleDateString()],
            ['Interest', l.interestLevel ? l.interestLevel.replace('_', ' ').toLowerCase() : null],
            ['AI calls', l.aiCallCount ? `${l.aiCallCount}${l.aiLastCallAt ? `, last ${new Date(l.aiLastCallAt).toLocaleDateString()}` : ''}` : null],
            ['Do not call', l.doNotCall ? 'Yes, AI calls are blocked' : null], ['Notes', l.notes]],
          links: l.aiCallCount ? [{ to: `/tenant/voice/calls?leadId=${l.id}`, label: 'See AI calls to this lead' }] : [],
          action: l.doNotCall && can('LEADS_UPDATE')
            ? { label: 'Allow AI calls again', run: () => updateLead(l.id, { doNotCall: false }) } : undefined,
        }
      }
      if (type === 'CLIENT') {
        const c = await getClient(id, role)
        return {
          title: `${c.firstName} ${c.lastName ?? ''}`.trim(),
          fields: [['Email', c.email], ['Phone', c.phone], ['Assigned to', agent(c.assignedAgentId)],
            ['Added', new Date(c.createdAt).toLocaleDateString()]],
          links: c.leadId ? [{ to: `/tenant/leads/${c.leadId}`, label: 'Open the lead this client came from' }] : [],
        }
      }
      const p = await getProperty(id, role)
      return {
        title: p.title,
        fields: [['Status', p.status.replace('_', ' ')], ['Category', p.category], ['Price', p.price?.toLocaleString('en-IN')],
          ['Address', [p.address, p.city].filter(Boolean).join(', ')], ['Bedrooms', p.bedrooms], ['Bathrooms', p.bathrooms],
          ['Area (sq ft)', p.areaSqFt], ['Assigned to', agent(p.assignedAgentId)], ['Description', p.description]],
        links: [],
      }
    }
    load().then(setShown).catch(e => setError(apiError(e, 'This record could not be found.')))
  }, [type, id, role, users, user?.id, can, reload])

  const back = BACK[type]
  return (
    <div style={{ padding: '32px 40px', display: 'grid', gap: 16, maxWidth: 1100 }}>
      <Link to={back.to} style={{ fontSize: 13, color: '#3b82f6' }}>← {back.label}</Link>
      {error && <div style={{ color: '#b91c1c' }}>{error}</div>}
      {shown && (
        <div style={{ display: 'grid', gridTemplateColumns: 'minmax(260px, 1fr) 2fr', gap: 16, alignItems: 'start' }}>
          <section style={card}>
            <h2 style={{ margin: 0, fontSize: 20, color: '#1e293b' }}>{shown.title}</h2>
            <dl style={{ margin: 0, display: 'grid', gridTemplateColumns: 'auto 1fr', gap: '6px 14px', fontSize: 13 }}>
              {shown.fields.filter(([, v]) => v !== undefined && v !== null && v !== '').map(([k, v]) => (
                <div key={k} style={{ display: 'contents' }}>
                  <dt style={{ color: '#64748b' }}>{k}</dt>
                  <dd style={{ margin: 0, color: '#0f172a', whiteSpace: 'pre-wrap' }}>{v}</dd>
                </div>
              ))}
            </dl>
            {shown.links.map(l => <Link key={l.to} to={l.to} style={{ fontSize: 13, color: '#3b82f6' }}>{l.label}</Link>)}
            {shown.action && (
              <button style={{ justifySelf: 'start', padding: '6px 12px', background: '#fff', border: '1px solid #cbd5e1', borderRadius: 6, fontSize: 13, cursor: 'pointer' }}
                      onClick={() => shown.action!.run().then(() => setReload(r => r + 1)).catch(e => setError(apiError(e, 'Could not save.')))}>
                {shown.action.label}
              </button>
            )}
          </section>
          {type === 'LEAD' && <LeadInsightPanel leadId={id} />}
          <DocumentsPanel type={type} id={id} />
          <ActivityPanel type={type} id={id} />
        </div>
      )}
    </div>
  )
}

const card: React.CSSProperties = { background: '#fff', borderRadius: 10, padding: 20, boxShadow: '0 1px 6px rgba(0,0,0,0.06)', display: 'grid', gap: 12 }
