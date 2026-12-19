import { useEffect, useState } from 'react'
import { useAuth } from '../../context/AuthContext'
import { getTasks, createTask, updateTask, getUsers, type TaskResponse, type TaskStatus, type UserResponse } from '../../api/tenantApi'
import { managesTenant } from '../../auth/roles'

const STATUS_COLOR: Record<TaskStatus, string> = {
  TODO:        '#64748b',
  IN_PROGRESS: '#3b82f6',
  DONE:        '#22c55e',
  CANCELLED:   '#ef4444',
}

const STATUSES: TaskStatus[] = ['TODO', 'IN_PROGRESS', 'DONE', 'CANCELLED']

export default function TenantTasksPage() {
  const { user } = useAuth()
  const role    = user?.role ?? ''
  const isAdmin = managesTenant(role)

  const [tasks,    setTasks]    = useState<TaskResponse[]>([])
  const [users,    setUsers]    = useState<UserResponse[]>([])
  const [loading,  setLoading]  = useState(true)
  const [error,    setError]    = useState('')
  const [success,  setSuccess]  = useState('')
  const [showForm, setShowForm] = useState(false)
  const [filter,   setFilter]   = useState<TaskStatus | ''>('')
  const [due,      setDue]      = useState<'' | 'OVERDUE' | 'TODAY' | 'WEEK' | 'NONE'>('')
  const [assignee, setAssignee] = useState('')
  const [form, setForm] = useState({ title: '', description: '', assignedToId: '', dueDate: '' })

  const load = () => {
    setLoading(true)
    getTasks(role)
      .then(setTasks)
      .catch(() => setError('Could not load tasks.'))
      .finally(() => setLoading(false))
  }

  useEffect(load, [])
  // Only admins can list users; everyone else's new tasks are assigned to themselves.
  useEffect(() => { if (isAdmin) getUsers().then(setUsers).catch(() => {}) }, [])

  const assigneeName = (id: string) => {
    if (id === user?.id) return 'You'
    const u = users.find((x) => x.authUserId === id)
    return u ? `${u.firstName} ${u.lastName}` : id.slice(0, 8)
  }

  const localDay = (offset = 0) => {
    const d = new Date()
    d.setDate(d.getDate() + offset)
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
  }
  const open = (t: TaskResponse) => t.status === 'TODO' || t.status === 'IN_PROGRESS'
  const matchesDue = (t: TaskResponse) => {
    const today = localDay()
    switch (due) {
      case 'OVERDUE': return open(t) && !!t.dueDate && t.dueDate < today
      case 'TODAY':   return t.dueDate === today
      case 'WEEK':    return !!t.dueDate && t.dueDate >= today && t.dueDate <= localDay(7)
      case 'NONE':    return !t.dueDate
      default:        return true
    }
  }
  const displayed = tasks.filter((t) => (!filter || t.status === filter) && matchesDue(t)
    && (!assignee || t.assignedToId === assignee))
  const assignees = [...new Set(tasks.map((t) => t.assignedToId).filter((id): id is string => !!id))]
  const personName = (id: string) => {
    if (id === user?.id) return 'Me'
    const u = users.find((x) => x.authUserId === id)
    return u ? `${u.firstName} ${u.lastName}` : 'A colleague'
  }

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault()
    try {
      await createTask({
        title: form.title,
        description: form.description || undefined,
        assignedToId: form.assignedToId || undefined,
        dueDate: form.dueDate || undefined,
      })
      setSuccess('Task created.')
      setTimeout(() => setSuccess(''), 3000)
      setShowForm(false)
      setForm({ title: '', description: '', assignedToId: '', dueDate: '' })
      load()
    } catch {
      setError('Failed to create task.')
    }
  }

  const handleStatusChange = async (id: string, status: TaskStatus) => {
    try {
      await updateTask(id, { status })
      load()
    } catch {
      setError('Failed to update task.')
    }
  }

  return (
    <div style={s.page}>
      <div style={s.header}>
        <h2 style={s.heading}>Tasks</h2>
        <button style={s.primaryBtn} onClick={() => setShowForm(!showForm)}>
          {showForm ? 'Cancel' : '+ New Task'}
        </button>
      </div>

      {success && <div style={s.successBanner}>{success}</div>}
      {error   && <div style={s.errorBanner}>{error}</div>}

      {showForm && (
        <form style={s.form} onSubmit={handleCreate}>
          <h3 style={s.formTitle}>New Task</h3>
          <div style={s.formGrid}>
            <div style={{ gridColumn: '1 / -1' }}>
              <label style={s.label}>Title *</label>
              <input style={s.input} required value={form.title} onChange={(e) => setForm((f) => ({ ...f, title: e.target.value }))} />
            </div>
            {isAdmin && (
              <div>
                <label style={s.label}>Assign To</label>
                <select style={s.input} value={form.assignedToId} onChange={(e) => setForm((f) => ({ ...f, assignedToId: e.target.value }))}>
                  <option value="">Me</option>
                  {users.filter((u) => u.authUserId && u.authUserId !== user?.id).map((u) => (
                    <option key={u.id} value={u.authUserId}>{u.firstName} {u.lastName} ({u.role})</option>
                  ))}
                </select>
              </div>
            )}
            <div>
              <label style={s.label}>Due Date</label>
              <input style={s.input} type="date" value={form.dueDate} onChange={(e) => setForm((f) => ({ ...f, dueDate: e.target.value }))} />
            </div>
            <div style={{ gridColumn: '1 / -1' }}>
              <label style={s.label}>Description</label>
              <textarea style={{ ...s.input, height: 60, resize: 'vertical' }} value={form.description} onChange={(e) => setForm((f) => ({ ...f, description: e.target.value }))} />
            </div>
          </div>
          <button style={{ ...s.primaryBtn, marginTop: 12 }} type="submit">Create Task</button>
        </form>
      )}

      <div style={s.toolbar}>
        <div style={s.chips}>
          <button style={{ ...s.chip, ...(filter === '' ? s.chipActive : {}) }} onClick={() => setFilter('')}>All</button>
          {STATUSES.map((st) => (
            <button key={st}
              style={{ ...s.chip, ...(filter === st ? { background: STATUS_COLOR[st], color: '#fff', borderColor: STATUS_COLOR[st] } : {}) }}
              onClick={() => setFilter(filter === st ? '' : st)}>
              {st.replace('_', ' ')}
            </button>
          ))}
        </div>
        <div style={{ display: 'flex', gap: 8, marginTop: 10 }}>
          <select aria-label="Due" value={due} onChange={(e) => setDue(e.target.value as typeof due)} style={s.filterSelect}>
            <option value="">Any due date</option>
            <option value="OVERDUE">Overdue</option>
            <option value="TODAY">Due today</option>
            <option value="WEEK">Due in the next 7 days</option>
            <option value="NONE">No due date</option>
          </select>
          {assignees.length > 1 && (
            <select aria-label="Assigned to" value={assignee} onChange={(e) => setAssignee(e.target.value)} style={s.filterSelect}>
              <option value="">Anyone</option>
              {assignees.map((id) => <option key={id} value={id}>{personName(id)}</option>)}
            </select>
          )}
        </div>
      </div>

      {loading ? <p style={s.msg}>Loading…</p> : displayed.length === 0 ? (
        <div style={s.empty}>No tasks found.</div>
      ) : (
        <div style={s.taskList}>
          {displayed.map((t) => (
            <div key={t.id} style={s.taskCard}>
              <div style={s.taskLeft}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                  <span style={{ color: STATUS_COLOR[t.status], fontSize: 16 }}>●</span>
                  <div style={{ fontWeight: 600, color: '#1e293b', textDecoration: t.status === 'DONE' ? 'line-through' : 'none' }}>{t.title}</div>
                </div>
                {t.description && <div style={{ fontSize: 12, color: '#64748b', marginTop: 4, marginLeft: 26 }}>{t.description}</div>}
                <div style={{ display: 'flex', gap: 16, marginTop: 6, marginLeft: 26, fontSize: 11, color: '#94a3b8' }}>
                  {t.dueDate && <span>Due: {new Date(t.dueDate).toLocaleDateString()}</span>}
                  {t.assignedToId && <span>Assigned: {assigneeName(t.assignedToId)}</span>}
                </div>
              </div>
              <div style={{ display: 'flex', gap: 6, flexShrink: 0 }}>
                {t.status === 'TODO' && (
                  <button style={s.startBtn} onClick={() => handleStatusChange(t.id, 'IN_PROGRESS')}>Start</button>
                )}
                {t.status === 'IN_PROGRESS' && (
                  <button style={s.doneBtn} onClick={() => handleStatusChange(t.id, 'DONE')}>Done</button>
                )}
                {(t.status === 'TODO' || t.status === 'IN_PROGRESS') && (
                  <button style={s.cancelBtn} onClick={() => handleStatusChange(t.id, 'CANCELLED')}>Cancel</button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  page:         { padding: '32px 40px' },
  header:       { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 20 },
  heading:      { margin: 0, fontSize: 24, fontWeight: 700, color: '#1e293b' },
  toolbar:      { marginBottom: 16 },
  filterSelect: { padding: '6px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, background: '#fff' },
  chips:        { display: 'flex', gap: 6 },
  chip:         { padding: '5px 12px', borderRadius: 20, border: '1px solid #d1d5db', background: '#fff', cursor: 'pointer', fontSize: 12, fontWeight: 500 },
  chipActive:   { background: '#3b82f6', color: '#fff', borderColor: '#3b82f6' },
  form:         { background: '#fff', borderRadius: 10, padding: 24, marginBottom: 24, boxShadow: '0 1px 8px rgba(0,0,0,0.08)' },
  formTitle:    { margin: '0 0 16px', fontSize: 16, fontWeight: 700 },
  formGrid:     { display: 'grid', gridTemplateColumns: 'repeat(2, 1fr)', gap: 12 },
  label:        { display: 'block', fontSize: 12, fontWeight: 600, color: '#64748b', marginBottom: 4 },
  input:        { width: '100%', padding: '8px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, boxSizing: 'border-box' },
  primaryBtn:   { padding: '9px 18px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, fontWeight: 600, cursor: 'pointer' },
  taskList:     { display: 'flex', flexDirection: 'column', gap: 8 },
  taskCard:     { background: '#fff', borderRadius: 8, padding: '14px 18px', boxShadow: '0 1px 4px rgba(0,0,0,0.06)', display: 'flex', justifyContent: 'space-between', alignItems: 'center' },
  taskLeft:     { flex: 1 },
  startBtn:     { padding: '5px 10px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 4, fontSize: 12, cursor: 'pointer' },
  doneBtn:      { padding: '5px 10px', background: '#22c55e', color: '#fff', border: 'none', borderRadius: 4, fontSize: 12, cursor: 'pointer' },
  cancelBtn:    { padding: '5px 10px', background: 'none', border: '1px solid #ef4444', color: '#ef4444', borderRadius: 4, fontSize: 12, cursor: 'pointer' },
  successBanner:{ background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  errorBanner:  { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  empty:        { background: '#fff', borderRadius: 10, padding: '48px', textAlign: 'center', color: '#64748b' },
  msg:          { textAlign: 'center', color: '#64748b', padding: 40 },
}
