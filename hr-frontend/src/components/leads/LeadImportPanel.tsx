import { useState } from 'react'
import { apiError } from '../../api/accountApi'
import { importLeads, type DuplicateRule, type ImportReport } from '../../api/leadToolsApi'
import type { UserResponse } from '../../api/tenantApi'

interface Props {
  colleagues: UserResponse[]      // empty when the person may not give leads to others
  onImported: (created: number) => void
  onClose: () => void
}

/** Upload a CSV, check it first, then import. Columns are found by their header names. */
export default function LeadImportPanel({ colleagues, onImported, onClose }: Props) {
  const [file, setFile] = useState<File | null>(null)
  const [duplicates, setDuplicates] = useState<DuplicateRule>('SKIP')
  const [agentId, setAgentId] = useState('')
  const [report, setReport] = useState<ImportReport | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  const run = async (preview: boolean) => {
    if (!file) return
    setBusy(true)
    setError('')
    try {
      const r = await importLeads(file, preview, duplicates, agentId || undefined)
      setReport(r)
      if (!preview) onImported(r.created)
    } catch (e) {
      setError(apiError(e, 'Could not read the file.'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <div style={box}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <h3 style={{ margin: 0, fontSize: 16, color: '#1e293b' }}>Import leads from a CSV file</h3>
        <button style={link} onClick={onClose}>Close</button>
      </div>
      <p style={muted}>
        The first row names the columns: <b>First name</b> (needed), Last name, Email, Phone, Source, Status, Notes.
        Up to 5,000 rows and 2 MB. You can save a sheet from Excel or Google Sheets as CSV.
      </p>
      <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap', alignItems: 'end' }}>
        <label style={label}>File
          <input type="file" accept=".csv,text/csv" onChange={e => { setFile(e.target.files?.[0] ?? null); setReport(null) }} />
        </label>
        <label style={label}>Leads already in the CRM (same email or phone)
          <select style={input} value={duplicates} onChange={e => { setDuplicates(e.target.value as DuplicateRule); setReport(null) }}>
            <option value="SKIP">Skip them</option>
            <option value="CREATE">Add them anyway</option>
          </select>
        </label>
        {colleagues.length > 0 && (
          <label style={label}>Give the new leads to
            <select style={input} value={agentId} onChange={e => setAgentId(e.target.value)}>
              <option value="">Me</option>
              {colleagues.map(u => <option key={u.id} value={u.authUserId}>{u.firstName} {u.lastName}</option>)}
            </select>
          </label>
        )}
        <button style={secondary} disabled={!file || busy} onClick={() => run(true)}>Check file</button>
        <button style={primary} disabled={!file || busy || !report?.preview || report.created === 0} onClick={() => run(false)}>
          Import {report?.preview ? report.created : ''} leads
        </button>
      </div>
      {error && <div style={{ color: '#b91c1c', fontSize: 13 }}>{error}</div>}
      {report && (
        <div style={{ fontSize: 13, color: '#334155', display: 'grid', gap: 6 }}>
          <div>
            {report.preview ? 'Checked' : 'Imported'}: {report.rows} rows. {report.preview ? 'Will add' : 'Added'} {report.created},
            {' '}{report.duplicates} already in the CRM, {report.failed} with problems.
          </div>
          {report.problems.length > 0 && (
            <ul style={{ margin: 0, paddingLeft: 18, maxHeight: 160, overflow: 'auto', color: '#64748b' }}>
              {report.problems.map(p => <li key={`${p.line}-${p.message}`}>Row {p.line}: {p.message}</li>)}
            </ul>
          )}
        </div>
      )}
    </div>
  )
}

const box: React.CSSProperties = { background: '#fff', borderRadius: 10, padding: 20, marginBottom: 20, boxShadow: '0 1px 8px rgba(0,0,0,0.08)', display: 'grid', gap: 12 }
const muted: React.CSSProperties = { margin: 0, fontSize: 13, color: '#64748b' }
const label: React.CSSProperties = { display: 'grid', gap: 4, fontSize: 12, fontWeight: 600, color: '#64748b' }
const input: React.CSSProperties = { padding: '7px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13 }
const primary: React.CSSProperties = { padding: '8px 16px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, fontWeight: 600, cursor: 'pointer' }
const secondary: React.CSSProperties = { ...primary, background: '#fff', color: '#334155', border: '1px solid #cbd5e1' }
const link: React.CSSProperties = { background: 'none', border: 'none', color: '#3b82f6', cursor: 'pointer', fontSize: 13 }
