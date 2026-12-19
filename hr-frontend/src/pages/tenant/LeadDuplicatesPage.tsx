import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { useAccess } from '../../auth/AccessContext'
import { apiError } from '../../api/accountApi'
import { getDuplicateLeads, mergeLeads, type DuplicateGroup } from '../../api/leadToolsApi'

/** Leads that look like the same person; pick the one to keep and merge the rest into it. */
export default function LeadDuplicatesPage() {
  const { can } = useAccess()
  const canMerge = can('LEADS_DELETE')
  const [groups, setGroups] = useState<DuplicateGroup[] | null>(null)
  const [keep, setKeep] = useState<Record<number, string>>({})
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [done, setDone] = useState('')

  const load = () => getDuplicateLeads().then(g => { setGroups(g); setKeep({}) }).catch(e => setError(apiError(e, 'Could not look for duplicates.')))
  useEffect(() => { load() }, [])

  const merge = async (index: number, group: DuplicateGroup) => {
    const keepId = keep[index] ?? group.leads[0].id
    setBusy(true)
    setError('')
    try {
      for (const lead of group.leads) {
        if (lead.id !== keepId) await mergeLeads(keepId, lead.id)
      }
      setDone(`Merged ${group.leads.length} leads into one.`)
      await load()
    } catch (e) {
      setError(apiError(e, 'Could not merge these leads.'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <div style={{ padding: '32px 40px', display: 'grid', gap: 16, maxWidth: 960 }}>
      <div>
        <Link to="/tenant/leads" style={{ fontSize: 13, color: '#3b82f6' }}>← Leads</Link>
        <h2 style={{ margin: '6px 0 0', fontSize: 24, color: '#1e293b' }}>Possible duplicates</h2>
        <p style={{ margin: '4px 0 0', fontSize: 13, color: '#64748b' }}>
          Leads with the same email, or the same phone number (last 10 digits). Merging keeps the lead you choose, fills its
          empty details from the others, adds their notes, and moves their notes, tasks, clients and AI calls to it.
        </p>
      </div>
      {error && <div style={{ color: '#b91c1c', fontSize: 13 }}>{error}</div>}
      {done && <div style={{ color: '#166534', fontSize: 13 }}>{done}</div>}
      {groups === null ? <p style={{ color: '#64748b' }}>Looking…</p> : groups.length === 0 ? (
        <div style={card}>No duplicates found.</div>
      ) : groups.map((group, i) => (
        <div key={group.leads.map(l => l.id).join()} style={card}>
          <div style={{ fontSize: 12, fontWeight: 700, color: '#64748b', textTransform: 'uppercase' }}>{group.reason}</div>
          <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: 13 }}>
            <tbody>
              {group.leads.map(l => (
                <tr key={l.id} style={{ borderTop: '1px solid #f1f5f9' }}>
                  {canMerge && (
                    <td style={{ padding: 8, width: 90 }}>
                      <label style={{ fontSize: 12 }}>
                        <input type="radio" name={`keep-${i}`} checked={(keep[i] ?? group.leads[0].id) === l.id}
                               onChange={() => setKeep({ ...keep, [i]: l.id })} /> Keep
                      </label>
                    </td>
                  )}
                  <td style={{ padding: 8, fontWeight: 600 }}>{l.firstName} {l.lastName}</td>
                  <td style={{ padding: 8 }}>{l.email}</td>
                  <td style={{ padding: 8 }}>{l.phone}</td>
                  <td style={{ padding: 8 }}>{l.status}</td>
                  <td style={{ padding: 8, color: '#64748b' }}>{new Date(l.createdAt).toLocaleDateString()}</td>
                </tr>
              ))}
            </tbody>
          </table>
          {canMerge && (
            <button disabled={busy} onClick={() => merge(i, group)}
                    style={{ justifySelf: 'start', padding: '7px 14px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, cursor: 'pointer', fontSize: 13 }}>
              Merge into the kept lead
            </button>
          )}
        </div>
      ))}
    </div>
  )
}

const card: React.CSSProperties = { background: '#fff', borderRadius: 10, padding: 16, boxShadow: '0 1px 6px rgba(0,0,0,0.06)', display: 'grid', gap: 10 }
