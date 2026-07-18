import { useEffect, useState } from 'react'
import {
  getCompanySettings, updateCompanySettings, getOffices, createOffice, deleteOffice,
  type CompanySettingsResponse, type OfficeLocationResponse,
} from '../../../api/tenantApi'

export default function SettingsPage() {
  const [settings, setSettings] = useState<CompanySettingsResponse | null>(null)
  const [offices,  setOffices]  = useState<OfficeLocationResponse[]>([])
  const [loading,  setLoading]  = useState(true)
  const [error,    setError]    = useState('')
  const [success,  setSuccess]  = useState('')
  const [officeForm, setOfficeForm] = useState({ name: '', address: '', city: '', phone: '', isHeadquarters: false })
  const [showOfficeForm, setShowOfficeForm] = useState(false)
  const [settingsForm, setSettingsForm] = useState({
    companyName: '', logoUrl: '', timezone: 'UTC', currency: 'USD', leadSources: '',
  })
  const [savingSettings, setSavingSettings] = useState(false)

  const load = () => {
    setLoading(true)
    Promise.all([getCompanySettings(true), getOffices(true)])
      .then(([s, o]) => {
        setSettings(s)
        setOffices(o)
        setSettingsForm({
          companyName: s.companyName ?? '',
          logoUrl: s.logoUrl ?? '',
          timezone: s.timezone,
          currency: s.currency,
          leadSources: s.leadSources ?? '',
        })
      })
      .catch(() => setError('Could not load settings.'))
      .finally(() => setLoading(false))
  }

  useEffect(load, [])

  const handleSaveSettings = async (e: React.FormEvent) => {
    e.preventDefault()
    setSavingSettings(true)
    try {
      await updateCompanySettings(settingsForm)
      setSuccess('Settings saved.')
      setTimeout(() => setSuccess(''), 3000)
      load()
    } catch {
      setError('Failed to save settings.')
    } finally {
      setSavingSettings(false)
    }
  }

  const handleAddOffice = async (e: React.FormEvent) => {
    e.preventDefault()
    try {
      await createOffice(officeForm)
      setSuccess('Office added.')
      setTimeout(() => setSuccess(''), 3000)
      setShowOfficeForm(false)
      setOfficeForm({ name: '', address: '', city: '', phone: '', isHeadquarters: false })
      getOffices(true).then(setOffices)
    } catch {
      setError('Failed to add office.')
    }
  }

  const handleDeleteOffice = async (id: number) => {
    if (!confirm('Remove this office location?')) return
    try {
      await deleteOffice(id)
      getOffices(true).then(setOffices)
    } catch {
      setError('Failed to remove office.')
    }
  }

  if (loading) return <p style={s.msg}>Loading…</p>

  return (
    <div style={s.page}>
      <h2 style={s.heading}>Company Settings</h2>

      {success && <div style={s.successBanner}>{success}</div>}
      {error   && <div style={s.errorBanner}>{error}</div>}

      {/* Company Settings Form */}
      <div style={s.card}>
        <h3 style={s.cardTitle}>General</h3>
        <form onSubmit={handleSaveSettings}>
          <div style={s.formGrid}>
            <div>
              <label style={s.label}>Company Name</label>
              <input style={s.input} value={settingsForm.companyName} onChange={(e) => setSettingsForm((f) => ({ ...f, companyName: e.target.value }))} />
            </div>
            <div>
              <label style={s.label}>Logo URL</label>
              <input style={s.input} value={settingsForm.logoUrl} onChange={(e) => setSettingsForm((f) => ({ ...f, logoUrl: e.target.value }))} placeholder="https://…" />
            </div>
            <div>
              <label style={s.label}>Timezone</label>
              <input style={s.input} value={settingsForm.timezone} onChange={(e) => setSettingsForm((f) => ({ ...f, timezone: e.target.value }))} placeholder="UTC" />
            </div>
            <div>
              <label style={s.label}>Currency</label>
              <input style={s.input} value={settingsForm.currency} onChange={(e) => setSettingsForm((f) => ({ ...f, currency: e.target.value }))} placeholder="USD" />
            </div>
            <div style={{ gridColumn: '1 / -1' }}>
              <label style={s.label}>Lead Sources (comma-separated)</label>
              <input style={s.input} value={settingsForm.leadSources} onChange={(e) => setSettingsForm((f) => ({ ...f, leadSources: e.target.value }))} placeholder="Website, Referral, Cold Call…" />
            </div>
          </div>
          <button style={{ ...s.primaryBtn, marginTop: 16 }} type="submit" disabled={savingSettings}>
            {savingSettings ? 'Saving…' : 'Save Settings'}
          </button>
        </form>
      </div>

      {/* Office Locations */}
      <div style={{ ...s.card, marginTop: 24 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16 }}>
          <h3 style={s.cardTitle}>Office Locations</h3>
          <button style={s.secondaryBtn} onClick={() => setShowOfficeForm(!showOfficeForm)}>
            {showOfficeForm ? 'Cancel' : '+ Add Office'}
          </button>
        </div>

        {showOfficeForm && (
          <form style={s.innerForm} onSubmit={handleAddOffice}>
            <div style={s.officeGrid}>
              {[['name', 'Name *'], ['address', 'Address'], ['city', 'City'], ['phone', 'Phone']].map(([key, label]) => (
                <div key={key}>
                  <label style={s.label}>{label}</label>
                  <input
                    style={s.input}
                    required={key === 'name'}
                    value={(officeForm as Record<string, string>)[key]}
                    onChange={(e) => setOfficeForm((f) => ({ ...f, [key]: e.target.value }))}
                  />
                </div>
              ))}
              <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginTop: 20 }}>
                <input type="checkbox" id="hq" checked={officeForm.isHeadquarters} onChange={(e) => setOfficeForm((f) => ({ ...f, isHeadquarters: e.target.checked }))} />
                <label htmlFor="hq" style={{ fontSize: 13, color: '#374151' }}>Headquarters</label>
              </div>
            </div>
            <button style={{ ...s.primaryBtn, marginTop: 12 }} type="submit">Add Office</button>
          </form>
        )}

        {offices.length === 0 ? (
          <p style={{ color: '#94a3b8', fontSize: 13 }}>No offices added yet.</p>
        ) : (
          <div style={s.officeList}>
            {offices.map((o) => (
              <div key={o.id} style={s.officeRow}>
                <div>
                  <div style={{ fontWeight: 600 }}>
                    {o.name}
                    {o.isHeadquarters && <span style={s.hqBadge}>HQ</span>}
                  </div>
                  <div style={{ fontSize: 12, color: '#64748b' }}>
                    {[o.address, o.city].filter(Boolean).join(', ')}
                    {o.phone && ` · ${o.phone}`}
                  </div>
                </div>
                <button style={s.removeBtn} onClick={() => handleDeleteOffice(o.id)}>Remove</button>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  page:         { padding: '32px 40px' },
  heading:      { margin: '0 0 24px', fontSize: 24, fontWeight: 700, color: '#1e293b' },
  card:         { background: '#fff', borderRadius: 10, padding: '24px', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  cardTitle:    { margin: '0 0 16px', fontSize: 17, fontWeight: 700, color: '#1e293b' },
  formGrid:     { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 14 },
  officeGrid:   { display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: 12, alignItems: 'end' },
  label:        { display: 'block', fontSize: 12, fontWeight: 600, color: '#64748b', marginBottom: 4 },
  input:        { width: '100%', padding: '8px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, boxSizing: 'border-box' },
  primaryBtn:   { padding: '9px 20px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, fontWeight: 600, cursor: 'pointer' },
  secondaryBtn: { padding: '7px 14px', background: 'none', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, cursor: 'pointer', color: '#374151' },
  innerForm:    { background: '#f8fafc', borderRadius: 8, padding: 16, marginBottom: 16 },
  officeList:   { display: 'flex', flexDirection: 'column', gap: 1 },
  officeRow:    { display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '12px 0', borderTop: '1px solid #f1f5f9' },
  hqBadge:     { display: 'inline-block', fontSize: 10, fontWeight: 700, padding: '1px 6px', borderRadius: 3, background: '#ede9fe', color: '#7c3aed', marginLeft: 6 },
  removeBtn:    { padding: '4px 10px', background: 'none', border: '1px solid #d1d5db', color: '#94a3b8', borderRadius: 4, fontSize: 12, cursor: 'pointer' },
  successBanner:{ background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, marginBottom: 16, fontSize: 13 },
  errorBanner:  { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 16, fontSize: 13 },
  msg:          { textAlign: 'center', color: '#64748b', padding: 40 },
}
