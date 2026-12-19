import { useCallback, useEffect, useState } from 'react'
import { apiError } from '../../api/accountApi'
import {
  createNote, deleteNote, getNotes, getTimeline,
  type NoteResponse, type RecordType, type TimelineEntry,
} from '../../api/tenantApi'
import { useAccess } from '../../auth/AccessContext'
import { useAuth } from '../../context/AuthContext'

const CHANGE: Record<RecordType, string> = { LEAD: 'LEADS_UPDATE', CLIENT: 'CLIENTS_MANAGE', PROPERTY: 'PROPERTIES_MANAGE' }

const ICON: Record<TimelineEntry['kind'], string> = {
  CREATED: '●', NOTE: '✎', TASK: '☐', APPOINTMENT: '📅', DEAL: '₹', CALL: '📞', CLIENT: '★',
}

/** Notes and the activity timeline of one lead, client or property. */
export default function ActivityPanel({ type, id }: { type: RecordType; id: string }) {
  const { user } = useAuth()
  const { can } = useAccess()
  const role = user?.role ?? ''
  const canNote = can(CHANGE[type])
  const [entries, setEntries] = useState<TimelineEntry[]>([])
  const [notes, setNotes] = useState<NoteResponse[]>([])
  const [text, setText] = useState('')
  const [error, setError] = useState('')

  const load = useCallback(() => {
    getTimeline(type, id, role).then(setEntries).catch(e => setError(apiError(e, 'Could not load activity.')))
    getNotes(type, id, role).then(setNotes).catch(() => setNotes([]))
  }, [type, id, role])
  useEffect(load, [load])

  const add = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!text.trim()) return
    try {
      await createNote({ entityType: type, entityId: id, content: text })
      setText('')
      load()
    } catch (err) {
      setError(apiError(err, 'Could not save the note.'))
    }
  }

  const remove = async (noteId: string) => {
    if (!window.confirm('Delete this note?')) return
    try {
      await deleteNote(noteId)
      load()
    } catch (err) {
      setError(apiError(err, 'Could not delete the note.'))
    }
  }

  const canDelete = (noteId: string) => {
    const note = notes.find(n => n.id === noteId)
    return canNote && note && (note.authorId === user?.id || can('LEADS_DELETE'))
  }

  return (
    <section style={card}>
      <h3 style={{ margin: 0, fontSize: 15, color: '#1e293b' }}>Activity</h3>
      {canNote && (
        <form onSubmit={add} style={{ display: 'grid', gap: 8 }}>
          <textarea value={text} onChange={e => setText(e.target.value)} placeholder="Add a note…" maxLength={10000}
                    style={{ padding: 10, border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, minHeight: 64, resize: 'vertical' }} />
          <button type="submit" disabled={!text.trim()}
                  style={{ justifySelf: 'start', padding: '7px 14px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, cursor: 'pointer', fontSize: 13 }}>
            Add note
          </button>
        </form>
      )}
      {error && <div style={{ color: '#b91c1c', fontSize: 13 }}>{error}</div>}
      <ol style={{ listStyle: 'none', margin: 0, padding: 0, display: 'grid', gap: 2 }}>
        {entries.map(entry => (
          <li key={`${entry.kind}-${entry.refId}`} style={{ display: 'grid', gridTemplateColumns: '28px 1fr auto', gap: 8, padding: '10px 0', borderTop: '1px solid #f1f5f9' }}>
            <span aria-hidden style={{ textAlign: 'center', color: '#64748b' }}>{ICON[entry.kind]}</span>
            <div>
              <div style={{ fontSize: 13, fontWeight: 600, color: '#0f172a' }}>{entry.title}</div>
              {entry.detail && <div style={{ fontSize: 13, color: '#475569', whiteSpace: 'pre-wrap' }}>{entry.detail}</div>}
              <div style={{ fontSize: 12, color: '#94a3b8' }}>{entry.at ? new Date(entry.at).toLocaleString() : ''}</div>
            </div>
            {entry.kind === 'NOTE' && canDelete(entry.refId) && (
              <button onClick={() => remove(entry.refId)} style={{ background: 'none', border: 'none', color: '#b91c1c', cursor: 'pointer', fontSize: 12 }}>
                Delete
              </button>
            )}
          </li>
        ))}
      </ol>
    </section>
  )
}

const card: React.CSSProperties = { background: '#fff', borderRadius: 10, padding: 20, boxShadow: '0 1px 6px rgba(0,0,0,0.06)', display: 'grid', gap: 12 }
