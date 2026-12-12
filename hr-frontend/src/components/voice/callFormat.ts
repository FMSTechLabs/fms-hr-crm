// Display helpers for AI call values.

export function formatDuration(seconds?: number) {
  if (!seconds) return '—'
  const m = Math.floor(seconds / 60)
  const s = seconds % 60
  return m ? `${m}m ${s}s` : `${s}s`
}

export function formatMoney(amount?: number, currency?: string) {
  if (amount === undefined || amount === null) return '—'
  return `${currency ?? ''} ${Number(amount).toFixed(2)}`.trim()
}

export function formatDateTime(value?: string) {
  return value ? new Date(value).toLocaleString() : '—'
}
