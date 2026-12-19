import { useCallback, useEffect, useRef, useState } from 'react'
import { apiError } from '../../api/accountApi'
import {
  ACCEPTED_FILES, deleteDocument, fileSize, listDocuments, openDocument, uploadDocument, type DocumentView,
} from '../../api/documentsApi'
import type { RecordType } from '../../api/tenantApi'
import { useAccess } from '../../auth/AccessContext'
import { useAuth } from '../../context/AuthContext'

const CHANGE: Record<RecordType, string> = { LEAD: 'LEADS_UPDATE', CLIENT: 'CLIENTS_MANAGE', PROPERTY: 'PROPERTIES_MANAGE' }

/** Files attached to a lead, client or property. The server checks type, size, plan storage and permissions. */
export default function DocumentsPanel({ type, id }: { type: RecordType; id: string }) {
  const { user } = useAuth()
  const { can } = useAccess()
  const canUpload = can(CHANGE[type])
  const [docs, setDocs] = useState<DocumentView[]>([])
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const input = useRef<HTMLInputElement>(null)

  const load = useCallback(() => {
    listDocuments(type, id).then(setDocs).catch(e => setError(apiError(e, 'Could not load files.')))
  }, [type, id])
  useEffect(load, [load])

  const upload = async (file: File | undefined) => {
    if (!file) return
    setBusy(true)
    setError('')
    try {
      await uploadDocument(type, id, file)
      load()
    } catch (e) {
      setError(apiError(e, 'Could not upload the file.'))
    } finally {
      setBusy(false)
      if (input.current) input.current.value = ''
    }
  }

  const remove = async (d: DocumentView) => {
    if (!window.confirm(`Delete ${d.fileName}?`)) return
    try {
      await deleteDocument(d.id)
      load()
    } catch (e) {
      setError(apiError(e, 'Could not delete the file.'))
    }
  }

  const mayDelete = (d: DocumentView) => canUpload && (d.uploadedBy === user?.id || can('LEADS_DELETE'))

  return (
    <section style={card}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <h3 style={{ margin: 0, fontSize: 16, color: '#1e293b' }}>Files</h3>
        {canUpload && (
          <>
            <input ref={input} type="file" accept={ACCEPTED_FILES} style={{ display: 'none' }}
                   onChange={e => upload(e.target.files?.[0])} />
            <button style={button} disabled={busy} onClick={() => input.current?.click()}>
              {busy ? 'Uploading…' : 'Upload file'}
            </button>
          </>
        )}
      </div>
      {error && <div style={{ color: '#b91c1c', fontSize: 13 }}>{error}</div>}
      {docs.length === 0 ? <p style={{ margin: 0, fontSize: 13, color: '#64748b' }}>No files yet.</p> : (
        <ul style={{ listStyle: 'none', margin: 0, padding: 0, display: 'grid', gap: 6 }}>
          {docs.map(d => (
            <li key={d.id} style={{ display: 'flex', gap: 10, alignItems: 'center', fontSize: 13 }}>
              <button style={link} onClick={() => openDocument(d).catch(e => setError(apiError(e, 'Could not open the file.')))}>
                {d.fileName}
              </button>
              <span style={{ color: '#94a3b8' }}>{fileSize(d.sizeBytes)} · {new Date(d.createdAt).toLocaleDateString()}</span>
              {mayDelete(d) && <button style={{ ...link, color: '#b91c1c', marginLeft: 'auto' }} onClick={() => remove(d)}>Delete</button>}
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}

const card: React.CSSProperties = { background: '#fff', borderRadius: 10, padding: 20, boxShadow: '0 1px 6px rgba(0,0,0,0.06)', display: 'grid', gap: 12 }
const button: React.CSSProperties = { padding: '6px 12px', background: '#fff', color: '#334155', border: '1px solid #cbd5e1', borderRadius: 6, fontSize: 13, cursor: 'pointer' }
const link: React.CSSProperties = { background: 'none', border: 'none', padding: 0, color: '#3b82f6', cursor: 'pointer', fontSize: 13, textAlign: 'left' }
