/** Shared look of the public website's pages. */
export const publicStyles: Record<string, React.CSSProperties> = {
  section: { maxWidth: 1080, margin: '0 auto', padding: '48px 24px' },
  h1: { fontSize: 40, lineHeight: 1.15, margin: '0 0 16px', color: '#0f172a' },
  h2: { fontSize: 28, margin: '0 0 12px', color: '#0f172a' },
  lead: { fontSize: 18, color: '#475569', lineHeight: 1.6, margin: '0 0 24px', maxWidth: 680 },
  primary: { display: 'inline-block', background: '#2563eb', color: '#fff', padding: '12px 22px', borderRadius: 8,
             textDecoration: 'none', fontWeight: 600, border: 'none', fontSize: 15, cursor: 'pointer' },
  secondary: { display: 'inline-block', background: '#fff', color: '#1e293b', padding: '12px 22px', borderRadius: 8,
               textDecoration: 'none', fontWeight: 600, border: '1px solid #cbd5e1', fontSize: 15 },
  grid: { display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))', gap: 20 },
  card: { background: '#fff', borderRadius: 12, padding: 24, border: '1px solid #e2e8f0' },
  muted: { color: '#64748b', fontSize: 14, lineHeight: 1.6 },
  prose: { maxWidth: 760, margin: '0 auto', padding: '48px 24px', color: '#334155', lineHeight: 1.7, fontSize: 15 },
}
