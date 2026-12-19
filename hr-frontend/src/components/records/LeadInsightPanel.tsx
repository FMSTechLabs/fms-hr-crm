import { useCallback, useEffect, useState } from 'react'
import { apiError } from '../../api/accountApi'
import { aiInsightAvailable, requestAiInsight } from '../../api/leadInsightApi'
import { createTask, getLead, type LeadAiInsight } from '../../api/tenantApi'
import { useAccess } from '../../auth/AccessContext'
import { useAuth } from '../../context/AuthContext'

const LABEL_COLOR = { HOT: '#dc2626', WARM: '#d97706', COLD: '#3b82f6' } as const

/** The AI's score for a lead and its suggested next step. Hidden when AI is off and the lead was never scored. */
export default function LeadInsightPanel({ leadId }: { leadId: string }) {
  const { can } = useAccess()
  const { user } = useAuth()
  const [insight, setInsight] = useState<LeadAiInsight | null>(null)
  const [agentId, setAgentId] = useState<string | undefined>()
  const [available, setAvailable] = useState(false)
  const [message, setMessage] = useState('')

  const load = useCallback(() => getLead(leadId, user?.role ?? '').then(l => { setInsight(l.aiInsight ?? null); setAgentId(l.assignedAgentId) }).catch(() => {}), [leadId, user?.role])
  useEffect(() => { load(); aiInsightAvailable().then(setAvailable).catch(() => setAvailable(false)) }, [load])
  useEffect(() => {
    if (insight?.status !== 'QUEUED') return
    const t = setInterval(load, 3000)
    return () => clearInterval(t)
  }, [insight?.status, load])

  if (!available && !insight) return null

  const ask = () => {
    setMessage('')
    requestAiInsight(leadId).then(l => setInsight(l.aiInsight ?? null)).catch(e => setMessage(apiError(e, 'Could not ask the AI.')))
  }
  const addTask = () => {
    if (!insight?.nextAction) return
    createTask({ title: insight.nextAction.slice(0, 250), description: insight.reason ?? undefined, dueDate: insight.followUpOn ?? undefined,
      assignedToId: agentId, entityType: 'LEAD', entityId: leadId })
      .then(() => setMessage('Follow-up task added.')).catch(e => setMessage(apiError(e, 'Could not add the task.')))
  }

  return (
    <section style={card}>
      <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
        <strong style={{ fontSize: 14, color: '#1e293b', flex: 1 }}>AI insight</strong>
        {available && can('LEADS_UPDATE') && insight?.status !== 'QUEUED' && (
          <button style={btn} onClick={ask}>{insight?.status === 'DONE' ? 'Score again' : 'Score with AI'}</button>
        )}
      </div>
      {insight?.status === 'QUEUED' && <span style={muted}>The AI is looking at this lead…</span>}
      {insight?.status === 'FAILED' && <span style={muted}>The AI could not score this lead just now. Try again later.</span>}
      {insight?.score != null && insight.label && (
        <>
          <div style={{ display: 'flex', alignItems: 'baseline', gap: 8 }}>
            <span style={{ fontSize: 28, fontWeight: 700, color: LABEL_COLOR[insight.label] }}>{insight.score}</span>
            <span style={{ fontWeight: 700, color: LABEL_COLOR[insight.label] }}>{insight.label.toLowerCase()}</span>
            {insight.scoredAt && <span style={muted}>scored {new Date(insight.scoredAt).toLocaleString()}</span>}
          </div>
          {insight.reason && <p style={{ margin: 0, fontSize: 13, color: '#334155' }}>{insight.reason}</p>}
          {insight.nextAction && (
            <div style={{ background: '#f8fafc', borderRadius: 6, padding: 10, fontSize: 13, display: 'grid', gap: 6 }}>
              <span><strong>Next step:</strong> {insight.nextAction}</span>
              {insight.followUpOn && <span style={muted}>By {new Date(insight.followUpOn).toLocaleDateString()}</span>}
              {can('TASKS_MANAGE') && <button style={{ ...btn, justifySelf: 'start' }} onClick={addTask}>Add as follow-up task</button>}
            </div>
          )}
          <span style={{ ...muted, fontSize: 11 }}>Suggested by AI from the lead's status, notes and calls. Check before acting.</span>
        </>
      )}
      {!insight && <span style={muted}>Get a score and a suggested next step from the lead's notes and calls.</span>}
      {message && <span style={{ fontSize: 13, color: '#334155' }}>{message}</span>}
    </section>
  )
}

const card: React.CSSProperties = { background: '#fff', borderRadius: 10, padding: 20, boxShadow: '0 1px 6px rgba(0,0,0,0.06)', display: 'grid', gap: 10 }
const btn: React.CSSProperties = { padding: '6px 12px', background: '#fff', border: '1px solid #cbd5e1', borderRadius: 6, fontSize: 13, cursor: 'pointer' }
const muted: React.CSSProperties = { fontSize: 12, color: '#64748b' }
