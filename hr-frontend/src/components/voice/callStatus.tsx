import type { VoiceCallStatus } from '../../api/voiceApi'

const LABEL: Record<VoiceCallStatus, string> = {
  QUEUED: 'Queued', DIALING: 'Dialling', RINGING: 'Ringing', IN_PROGRESS: 'In call',
  COMPLETED: 'Completed', NO_ANSWER: 'No answer', BUSY: 'Busy', FAILED: 'Failed',
  INVALID_NUMBER: 'Invalid number', CANCELLED: 'Cancelled',
}

const COLOR: Record<VoiceCallStatus, string> = {
  QUEUED: '#64748b', DIALING: '#3b82f6', RINGING: '#3b82f6', IN_PROGRESS: '#8b5cf6',
  COMPLETED: '#16a34a', NO_ANSWER: '#d97706', BUSY: '#d97706', FAILED: '#dc2626',
  INVALID_NUMBER: '#dc2626', CANCELLED: '#64748b',
}

export function CallStatusBadge({ status }: { status: VoiceCallStatus }) {
  return (
    <span style={{ color: COLOR[status], fontWeight: 600, fontSize: 12, whiteSpace: 'nowrap' }}>● {LABEL[status]}</span>
  )
}
