import { Link } from 'react-router-dom'
import PublicLayout from './PublicLayout'
import { publicStyles as p } from './publicStyles'

const HIGHLIGHTS = [
  { title: 'Every lead in one place', text: 'Capture leads, follow them up with tasks and appointments, and see what every agent is working on.' },
  { title: 'Your team, your rules', text: 'Invite colleagues by email, group them into teams, and decide exactly what each role may see and change.' },
  { title: 'AI calling centre', text: 'Let an AI voice agent make first calls, then read the summary and transcript in the CRM.' },
]

export default function LandingPage() {
  return (
    <PublicLayout>
      <section style={{ ...p.section, paddingTop: 72 }}>
        <h1 style={p.h1}>The CRM built for recruitment and property agencies</h1>
        <p style={p.lead}>
          Leads, clients, properties, deals and calls for your whole agency, with each agent seeing just their own
          work. Set up your agency in a couple of minutes.
        </p>
        <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap' }}>
          <Link to="/register" style={p.primary}>Start your free trial</Link>
          <Link to="/pricing" style={p.secondary}>See pricing</Link>
        </div>
      </section>
      <section style={p.section}>
        <div style={p.grid}>
          {HIGHLIGHTS.map(h => (
            <div key={h.title} style={p.card}>
              <h3 style={{ margin: '0 0 8px', color: '#0f172a' }}>{h.title}</h3>
              <p style={p.muted}>{h.text}</p>
            </div>
          ))}
        </div>
        <p style={{ ...p.muted, marginTop: 24 }}>
          <Link to="/features">See all features</Link>
        </p>
      </section>
    </PublicLayout>
  )
}
