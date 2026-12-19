import { useEffect, useState } from 'react'
import { apiError } from '../../api/accountApi'
import { exportReport, listReports, runReport, type ReportInfo, type ReportTable } from '../../api/reportsApi'
import { useAccess } from '../../auth/AccessContext'

const day = (offset = 0) => {
  const d = new Date()
  d.setDate(d.getDate() + offset)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

/** The agency's reports: pick one and a period, read the table, download it as CSV or Excel. */
export default function ReportsPage() {
  const { can } = useAccess()
  const canExport = can('REPORTS_EXPORT')
  const [reports, setReports] = useState<ReportInfo[]>([])
  const [report, setReport] = useState('')
  const [from, setFrom] = useState(day(-29))
  const [to, setTo] = useState(day())
  const [table, setTable] = useState<ReportTable | null>(null)
  const [error, setError] = useState('')

  useEffect(() => {
    listReports().then(r => { setReports(r); if (r.length) setReport(r[0].id) })
      .catch(e => setError(apiError(e, 'Could not load reports.')))
  }, [])

  useEffect(() => {
    if (!report) return
    setError('')
    runReport(report, from, to).then(setTable).catch(e => { setTable(null); setError(apiError(e, 'Could not run the report.')) })
  }, [report, from, to])

  const download = (format: 'csv' | 'xlsx') =>
    exportReport(report, from, to, format).catch(e => setError(apiError(e, 'Could not download the report.')))

  const cell = (v: string | number) => (typeof v === 'number' ? v.toLocaleString('en-IN') : v)

  return (
    <div style={{ padding: '32px 40px', display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0, fontSize: 24, color: '#1e293b' }}>Reports</h2>
      <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap', alignItems: 'end' }}>
        <label style={label}>Report
          <select style={input} value={report} onChange={e => setReport(e.target.value)}>
            {reports.map(r => <option key={r.id} value={r.id}>{r.title}</option>)}
          </select>
        </label>
        <label style={label}>From<input type="date" style={input} value={from} max={to} onChange={e => setFrom(e.target.value)} /></label>
        <label style={label}>To<input type="date" style={input} value={to} min={from} onChange={e => setTo(e.target.value)} /></label>
        {canExport && table && (
          <>
            <button style={button} onClick={() => download('csv')}>Download CSV</button>
            <button style={button} onClick={() => download('xlsx')}>Download Excel</button>
          </>
        )}
      </div>
      {error && <div style={{ color: '#b91c1c', fontSize: 13 }}>{error}</div>}
      {table && (
        <section style={{ background: '#fff', borderRadius: 10, padding: 16, boxShadow: '0 1px 6px rgba(0,0,0,0.06)', display: 'grid', gap: 8 }}>
          <p style={{ margin: 0, fontSize: 13, color: '#64748b' }}>{table.description}</p>
          {table.rows.length === 0 ? <p style={{ margin: 0, color: '#64748b' }}>Nothing in this period.</p> : (
            <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: 13 }}>
              <thead>
                <tr>{table.columns.map((c, i) => <th key={c} style={{ ...th, textAlign: i === 0 ? 'left' : 'right' }}>{c}</th>)}</tr>
              </thead>
              <tbody>
                {table.rows.map((row, r) => (
                  <tr key={r} style={{ borderTop: '1px solid #f1f5f9', fontWeight: row[0] === 'Total' ? 700 : 400 }}>
                    {row.map((v, i) => <td key={i} style={{ padding: '8px 10px', textAlign: i === 0 ? 'left' : 'right' }}>{cell(v)}</td>)}
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </section>
      )}
    </div>
  )
}

const label: React.CSSProperties = { display: 'grid', gap: 4, fontSize: 12, fontWeight: 600, color: '#64748b' }
const input: React.CSSProperties = { padding: '7px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13 }
const button: React.CSSProperties = { padding: '8px 14px', background: '#fff', color: '#334155', border: '1px solid #cbd5e1', borderRadius: 6, fontSize: 13, cursor: 'pointer' }
const th: React.CSSProperties = { padding: '8px 10px', background: '#f8fafc', fontSize: 11, fontWeight: 700, color: '#64748b', textTransform: 'uppercase' }
