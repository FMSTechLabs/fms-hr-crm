import { useEffect, useState } from 'react'
import { useAuth } from '../../../context/AuthContext'
import { useAccess } from '../../../auth/AccessContext'
import {
  apiError, createAccountRequest, getAccountOverview, getAccountRequests, getAuditHistory, getNotificationSettings,
  readableAction, REQUEST_LABEL, saveNotificationSettings, withdrawAccountRequest,
  type AccountOverview, type AccountRequest, type AccountRequestType, type AuditEntry, type NotificationSettings,
} from '../../../api/accountApi'

type Tab = 'overview' | 'notifications' | 'requests' | 'audit'

/** The customer's account area: subscription and usage, notifications, requests to us, audit history. */
export default function AccountPage() {
  const { can } = useAccess()
  const tabs: { id: Tab; label: string; show: boolean }[] = [
    { id: 'overview', label: 'Subscription & usage', show: can('BILLING_VIEW') },
    { id: 'notifications', label: 'Notifications', show: can('COMPANY_SETTINGS_VIEW') },
    { id: 'requests', label: 'Requests', show: can('BILLING_VIEW') || can('COMPANY_SETTINGS_MANAGE') },
    { id: 'audit', label: 'Audit history', show: can('COMPANY_SETTINGS_MANAGE') },
  ]
  const visible = tabs.filter(t => t.show)
  const [tab, setTab] = useState<Tab | null>(null)
  const current = tab && visible.some(t => t.id === tab) ? tab : visible[0]?.id

  return (
    <div style={s.page}>
      <h2 style={s.heading}>Account</h2>
      <div style={s.tabs}>
        {visible.map(t => (
          <button key={t.id} onClick={() => setTab(t.id)}
                  style={{ ...s.tab, ...(current === t.id ? s.tabActive : {}) }}>{t.label}</button>
        ))}
      </div>
      {current === 'overview' && <Overview />}
      {current === 'notifications' && <Notifications canEdit={can('COMPANY_SETTINGS_MANAGE')} />}
      {current === 'requests' && <Requests />}
      {current === 'audit' && <Audit />}
      {!current && <p style={s.muted}>Loading…</p>}
    </div>
  )
}

function Overview() {
  const [data, setData] = useState<AccountOverview | null>(null)
  const [error, setError] = useState('')
  useEffect(() => { getAccountOverview().then(setData).catch(e => setError(apiError(e, 'Could not load the overview.'))) }, [])
  if (error) return <div style={s.error}>{error}</div>
  if (!data) return <p style={s.muted}>Loading…</p>
  const sub = data.subscription
  const ends = sub.expiresAt ? new Date(sub.expiresAt) : null
  const daysLeft = ends ? Math.ceil((ends.getTime() - Date.now()) / 86_400_000) : null
  const price = sub.monthlyPrice != null && sub.currency
    ? new Intl.NumberFormat(undefined, { style: 'currency', currency: sub.currency, maximumFractionDigits: 0 }).format(sub.monthlyPrice) + ' / month'
    : 'Priced by agreement'
  return (
    <>
      <div style={s.card}>
        <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: 12 }}>
          <div>
            <div style={s.label}>Plan</div>
            <div style={{ fontSize: 22, fontWeight: 700 }}>{sub.planName}</div>
            <div style={s.muted}>{price}</div>
          </div>
          <div>
            <div style={s.label}>Status</div>
            <span style={{ ...s.badge, ...(sub.status === 'TRIAL' ? s.badgeTrial : sub.status === 'ACTIVE' ? s.badgeOk : s.badgeWarn) }}>
              {sub.status === 'TRIAL' ? 'Free trial' : sub.status.charAt(0) + sub.status.slice(1).toLowerCase()}
            </span>
          </div>
          <div>
            <div style={s.label}>{sub.status === 'TRIAL' ? 'Trial ends' : 'Renews or ends'}</div>
            <div style={{ fontWeight: 600 }}>{ends ? ends.toLocaleDateString() : 'No end date'}</div>
            {daysLeft != null && daysLeft >= 0 && <div style={s.muted}>{daysLeft} day{daysLeft === 1 ? '' : 's'} left</div>}
            {daysLeft != null && daysLeft < 0 && <div style={{ ...s.muted, color: '#b91c1c' }}>Ended</div>}
          </div>
        </div>
        <p style={{ ...s.muted, marginTop: 12 }}>Changing plan and paying online arrive with billing; until then, ask us from the Requests tab.</p>
      </div>
      <div style={s.grid}>
        <Usage label="Team members" used={data.teamSeatsUsed} limit={data.teamSeatsLimit} />
        <Usage label="Read-only seats" used={data.viewerSeatsUsed} limit={data.viewerSeatsLimit} />
        <Usage label="Storage (MB)" used={data.storageUsedMb} limit={data.storageLimitMb} note="Measured once file uploads arrive" />
        <Stat label="Active users" value={data.activeUsers} />
        <Stat label="Pending invitations" value={data.pendingInvitations} />
        <Stat label="Leads" value={data.leads} />
        <Stat label="Clients" value={data.clients} />
        <Stat label="Properties" value={data.properties} />
        <Stat label="AI call minutes this month" value={data.aiCallMinutesThisMonth} />
      </div>
    </>
  )
}

function Usage({ label, used, limit, note }: { label: string; used: number | null; limit: number | null; note?: string }) {
  const share = used != null && limit ? Math.min(100, Math.round((used / limit) * 100)) : null
  return (
    <div style={s.card}>
      <div style={s.label}>{label}</div>
      <div style={{ fontSize: 22, fontWeight: 700 }}>
        {used ?? '–'} <span style={{ fontSize: 14, fontWeight: 400, color: '#64748b' }}>of {limit ?? 'unlimited'}</span>
      </div>
      {share != null && (
        <div style={s.track}><div style={{ ...s.fill, width: `${share}%`, background: share >= 90 ? '#dc2626' : '#2563eb' }} /></div>
      )}
      {note && used == null && <div style={s.muted}>{note}</div>}
    </div>
  )
}

function Stat({ label, value }: { label: string; value: number }) {
  return (
    <div style={s.card}>
      <div style={s.label}>{label}</div>
      <div style={{ fontSize: 22, fontWeight: 700 }}>{value.toLocaleString()}</div>
    </div>
  )
}

const NOTIFICATION_CHOICES: { key: keyof Omit<NotificationSettings, 'billingEmail'>; label: string; hint: string }[] = [
  { key: 'leadAssigned', label: 'Lead assigned', hint: 'Email agents when a lead is assigned to them.' },
  { key: 'appointmentReminders', label: 'Appointment reminders', hint: 'Remind people of their appointments.' },
  { key: 'taskDue', label: 'Tasks due', hint: 'Tell people when their tasks are due.' },
  { key: 'dailySummary', label: 'Daily summary', hint: 'A morning email to managers with yesterday’s activity.' },
  { key: 'billingAlerts', label: 'Billing alerts', hint: 'Trial ending, payment due and similar account emails.' },
]

function Notifications({ canEdit }: { canEdit: boolean }) {
  const [settings, setSettings] = useState<NotificationSettings | null>(null)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  useEffect(() => { getNotificationSettings().then(setSettings).catch(e => setError(apiError(e, 'Could not load the settings.'))) }, [])
  if (error && !settings) return <div style={s.error}>{error}</div>
  if (!settings) return <p style={s.muted}>Loading…</p>
  const save = async () => {
    setError(''); setMessage('')
    try {
      setSettings(await saveNotificationSettings(settings))
      setMessage('Saved.')
    } catch (e) {
      setError(apiError(e, 'Could not save the settings.'))
    }
  }
  return (
    <div style={s.card}>
      {NOTIFICATION_CHOICES.map(c => (
        <label key={c.key} style={s.choice}>
          <input type="checkbox" checked={settings[c.key]} disabled={!canEdit}
                 onChange={e => setSettings({ ...settings, [c.key]: e.target.checked })} />
          <span><strong>{c.label}</strong><br /><span style={s.muted}>{c.hint}</span></span>
        </label>
      ))}
      <label style={{ display: 'grid', gap: 6, marginTop: 8, fontSize: 13, fontWeight: 500 }}>
        Billing emails also go to (optional)
        <input style={s.input} type="email" value={settings.billingEmail ?? ''} disabled={!canEdit}
               onChange={e => setSettings({ ...settings, billingEmail: e.target.value })} placeholder="accounts@your-agency.com" />
      </label>
      {error && <div style={s.error}>{error}</div>}
      {message && <div style={s.ok}>{message}</div>}
      {canEdit
        ? <button style={s.primary} onClick={save}>Save</button>
        : <p style={s.muted}>Only people who manage company settings can change these.</p>}
    </div>
  )
}

function Requests() {
  const { user } = useAuth()
  const isOwner = user?.role === 'TENANT_OWNER'
  const [requests, setRequests] = useState<AccountRequest[]>([])
  const [form, setForm] = useState<{ type: AccountRequestType; subject: string; message: string }>({ type: 'SUPPORT', subject: '', message: '' })
  const [error, setError] = useState('')
  const [sending, setSending] = useState(false)
  const load = () => getAccountRequests().then(setRequests).catch(e => setError(apiError(e, 'Could not load requests.')))
  useEffect(() => { load() }, [])

  const submit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (form.type === 'CANCELLATION' && !window.confirm('Ask us to close your agency’s account? You can withdraw the request while it is open.')) return
    setError(''); setSending(true)
    try {
      await createAccountRequest(form.type, form.subject || undefined, form.message || undefined)
      setForm({ type: 'SUPPORT', subject: '', message: '' })
      await load()
    } catch (err) {
      setError(apiError(err, 'Could not send the request.'))
    } finally {
      setSending(false)
    }
  }
  const withdraw = async (id: string) => {
    try { await withdrawAccountRequest(id); await load() } catch (err) { setError(apiError(err, 'Could not withdraw it.')) }
  }

  return (
    <>
      <form onSubmit={submit} style={{ ...s.card, display: 'grid', gap: 10 }}>
        <strong>Ask us</strong>
        <select style={s.input} value={form.type} onChange={e => setForm({ ...form, type: e.target.value as AccountRequestType })}>
          <option value="SUPPORT">Support: a question or a problem</option>
          {isOwner && <option value="DATA_EXPORT">Data export: a copy of all our data</option>}
          {isOwner && <option value="CANCELLATION">Close our account</option>}
        </select>
        <input style={s.input} placeholder={form.type === 'SUPPORT' ? 'Subject' : 'Subject (optional)'} value={form.subject}
               onChange={e => setForm({ ...form, subject: e.target.value })} required={form.type === 'SUPPORT'} maxLength={200} />
        <textarea style={{ ...s.input, minHeight: 80 }} placeholder="Details (optional)" value={form.message}
                  onChange={e => setForm({ ...form, message: e.target.value })} maxLength={4000} />
        {error && <div style={s.error}>{error}</div>}
        <button style={s.primary} disabled={sending}>{sending ? 'Sending…' : 'Send request'}</button>
      </form>
      <div style={s.card}>
        <strong>Your requests</strong>
        {requests.length === 0 && <p style={s.muted}>None yet.</p>}
        {requests.map(r => (
          <div key={r.id} style={s.row}>
            <div style={{ flex: 1 }}>
              <div><strong>{REQUEST_LABEL[r.type]}</strong> · {r.subject}</div>
              <div style={s.muted}>{new Date(r.createdAt).toLocaleString()} by {r.requestedBy} · {r.status.replace('_', ' ').toLowerCase()}</div>
              {r.resolutionNote && <div style={{ fontSize: 13, marginTop: 4 }}>Our reply: {r.resolutionNote}</div>}
            </div>
            {(r.status === 'OPEN' || r.status === 'IN_PROGRESS') && (
              <button style={s.secondary} onClick={() => withdraw(r.id)}>Withdraw</button>
            )}
          </div>
        ))}
      </div>
    </>
  )
}

function Audit() {
  const [entries, setEntries] = useState<AuditEntry[] | null>(null)
  const [error, setError] = useState('')
  useEffect(() => { getAuditHistory().then(setEntries).catch(e => setError(apiError(e, 'Could not load the history.'))) }, [])
  if (error) return <div style={s.error}>{error}</div>
  if (!entries) return <p style={s.muted}>Loading…</p>
  return (
    <div style={s.card}>
      {entries.length === 0 && <p style={s.muted}>Nothing recorded yet.</p>}
      {entries.map((e, i) => (
        <div key={i} style={s.row}>
          <div style={{ flex: 1 }}>
            <div><strong>{readableAction(e.action)}</strong> · {e.details}</div>
            <div style={s.muted}>{new Date(e.at).toLocaleString()} · {e.actor}</div>
          </div>
        </div>
      ))}
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  page: { padding: 32, maxWidth: 1000 },
  heading: { margin: '0 0 16px', fontSize: 24, color: '#1e293b' },
  tabs: { display: 'flex', gap: 4, borderBottom: '1px solid #e2e8f0', marginBottom: 20, flexWrap: 'wrap' },
  tab: { background: 'none', border: 'none', padding: '10px 14px', cursor: 'pointer', fontSize: 14, color: '#475569', borderBottom: '2px solid transparent' },
  tabActive: { color: '#1d4ed8', borderBottom: '2px solid #1d4ed8', fontWeight: 600 },
  card: { background: '#fff', borderRadius: 10, padding: 20, border: '1px solid #e2e8f0', marginBottom: 16 },
  grid: { display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(200px, 1fr))', gap: 12 },
  label: { fontSize: 12, color: '#64748b', textTransform: 'uppercase', letterSpacing: 0.4, marginBottom: 4 },
  muted: { fontSize: 13, color: '#64748b' },
  badge: { display: 'inline-block', padding: '3px 10px', borderRadius: 999, fontSize: 13, fontWeight: 600 },
  badgeTrial: { background: '#dbeafe', color: '#1d4ed8' },
  badgeOk: { background: '#dcfce7', color: '#166534' },
  badgeWarn: { background: '#fef3c7', color: '#92400e' },
  track: { height: 6, background: '#e2e8f0', borderRadius: 3, marginTop: 8, overflow: 'hidden' },
  fill: { height: '100%' },
  choice: { display: 'flex', gap: 10, alignItems: 'flex-start', padding: '8px 0', fontSize: 14 },
  input: { padding: '9px 11px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 14, fontFamily: 'inherit' },
  primary: { background: '#2563eb', color: '#fff', border: 'none', borderRadius: 6, padding: '10px 16px', fontWeight: 600, cursor: 'pointer', justifySelf: 'start', marginTop: 8 },
  secondary: { background: '#fff', color: '#334155', border: '1px solid #cbd5e1', borderRadius: 6, padding: '6px 12px', cursor: 'pointer' },
  row: { display: 'flex', gap: 12, alignItems: 'center', padding: '10px 0', borderTop: '1px solid #f1f5f9' },
  error: { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '8px 12px', borderRadius: 6, fontSize: 13, marginTop: 8 },
  ok: { background: '#dcfce7', color: '#166534', padding: '8px 12px', borderRadius: 6, fontSize: 13, marginTop: 8 },
}
