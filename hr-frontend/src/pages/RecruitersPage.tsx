import { useEffect, useState } from 'react'
import {
  getRecruiters,
  createRecruiter,
  deactivateRecruiter,
  type RecruiterResponse,
  type RecruiterRequest,
} from '../api/recruitersApi'

export default function RecruitersPage() {
  const [recruiters, setRecruiters] = useState<RecruiterResponse[]>([])
  const [total, setTotal]           = useState(0)
  const [page, setPage]             = useState(0)
  const [loading, setLoading]       = useState(true)
  const [showForm, setShowForm]     = useState(false)
  const [error, setError]           = useState('')
  const [form, setForm]             = useState<RecruiterRequest>({
    name: '', email: '', phone: '', loginPassword: '',
  })

  const load = (p: number) => {
    setLoading(true)
    getRecruiters(p)
      .then((res) => { setRecruiters(res.content); setTotal(res.totalElements) })
      .catch(() => setError('Could not load recruiters.'))
      .finally(() => setLoading(false))
  }

  useEffect(() => { load(page) }, [page])

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault()
    try {
      await createRecruiter(form)
      setForm({ name: '', email: '', phone: '', loginPassword: '' })
      setShowForm(false)
      load(0)
    } catch {
      setError('Failed to create recruiter.')
    }
  }

  const handleDeactivate = async (id: string) => {
    if (!confirm('Deactivate this recruiter?')) return
    try {
      await deactivateRecruiter(id)
      load(page)
    } catch {
      setError('Failed to deactivate recruiter.')
    }
  }

  return (
    <div style={styles.page}>
      <div style={styles.header}>
        <h2 style={styles.heading}>Recruiters</h2>
        <button style={styles.primaryBtn} onClick={() => setShowForm(!showForm)}>
          {showForm ? 'Cancel' : '+ Add Recruiter'}
        </button>
      </div>

      {showForm && (
        <form style={styles.form} onSubmit={handleCreate}>
          <h3 style={{ margin: '0 0 16px', color: '#1e293b' }}>New Recruiter</h3>
          {[
            { key: 'name',          label: 'Full Name *',    required: true },
            { key: 'email',         label: 'Email',          type: 'email' },
            { key: 'phone',         label: 'Phone' },
            { key: 'loginPassword', label: 'Temp Password *', type: 'password', required: true },
          ].map(({ key, label, type = 'text', required }) => (
            <div key={key} style={{ marginBottom: 12 }}>
              <label style={styles.label}>{label}</label>
              <input
                style={styles.input}
                type={type}
                required={required}
                value={(form as any)[key] ?? ''}
                onChange={(e) => setForm((f) => ({ ...f, [key]: e.target.value }))}
              />
            </div>
          ))}
          <button style={styles.primaryBtn} type="submit">Create Recruiter</button>
        </form>
      )}

      {error && <p style={{ color: '#ef4444', marginBottom: 12 }}>{error}</p>}

      {loading ? (
        <p style={styles.msg}>Loading…</p>
      ) : (
        <>
          <table style={styles.table}>
            <thead>
              <tr>
                {['Name', 'Email', 'Phone', 'Status', 'Created', ''].map((h) => (
                  <th key={h} style={styles.th}>{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {recruiters.map((r) => (
                <tr key={r.id}>
                  <td style={styles.td}>{r.name}</td>
                  <td style={styles.td}>{r.email || '—'}</td>
                  <td style={styles.td}>{r.phone || '—'}</td>
                  <td style={styles.td}>
                    <span style={{ color: r.active ? '#22c55e' : '#ef4444', fontWeight: 600 }}>
                      {r.active ? 'Active' : 'Inactive'}
                    </span>
                  </td>
                  <td style={styles.td}>{new Date(r.createdAt).toLocaleDateString()}</td>
                  <td style={styles.td}>
                    {r.active && (
                      <button style={styles.dangerBtn} onClick={() => handleDeactivate(r.id)}>
                        Deactivate
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <div style={styles.pagination}>
            <button disabled={page === 0} style={styles.pageBtn} onClick={() => setPage(page - 1)}>← Prev</button>
            <span style={{ fontSize: 13, color: '#64748b' }}>Page {page + 1} · {total} recruiters</span>
            <button disabled={recruiters.length < 20} style={styles.pageBtn} onClick={() => setPage(page + 1)}>Next →</button>
          </div>
        </>
      )}
    </div>
  )
}

const styles: Record<string, React.CSSProperties> = {
  page: { padding: '32px 40px', flex: 1 },
  header: { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 20 },
  heading: { margin: 0, fontSize: 24, fontWeight: 700, color: '#1e293b' },
  form: { background: '#fff', borderRadius: 10, padding: 24, marginBottom: 24, boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  label: { display: 'block', fontSize: 13, fontWeight: 500, color: '#374151', marginBottom: 4 },
  input: { width: '100%', padding: '9px 12px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 14, boxSizing: 'border-box' },
  primaryBtn: { padding: '10px 20px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 14, fontWeight: 600, cursor: 'pointer' },
  dangerBtn: { padding: '5px 12px', background: '#ef4444', color: '#fff', border: 'none', borderRadius: 4, fontSize: 12, cursor: 'pointer' },
  table: { width: '100%', borderCollapse: 'collapse', background: '#fff', borderRadius: 10 },
  th: { textAlign: 'left', padding: '10px 16px', background: '#f8fafc', fontSize: 12, fontWeight: 600, color: '#64748b', textTransform: 'uppercase', letterSpacing: 0.5 },
  td: { padding: '12px 16px', borderTop: '1px solid #f1f5f9', fontSize: 14, color: '#374151' },
  pagination: { display: 'flex', alignItems: 'center', gap: 16, marginTop: 16, justifyContent: 'center' },
  pageBtn: { padding: '6px 14px', border: '1px solid #d1d5db', borderRadius: 6, background: '#fff', cursor: 'pointer', fontSize: 13 },
  msg: { textAlign: 'center', color: '#64748b', padding: 40 },
}
