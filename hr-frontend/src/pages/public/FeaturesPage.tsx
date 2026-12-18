import { Link } from 'react-router-dom'
import PublicLayout from './PublicLayout'
import { publicStyles as p } from './publicStyles'

const FEATURES = [
  { title: 'Leads and pipeline', text: 'Add leads, set their status, assign them to agents, and keep notes on every conversation.' },
  { title: 'Clients and properties', text: 'Keep your clients and listings together and link them to the deals they lead to.' },
  { title: 'Appointments and tasks', text: 'Plan viewings and follow-ups, and see what is due today.' },
  { title: 'Deals', text: 'Track every deal from first offer to closed, with the value of what is open.' },
  { title: 'Teams and roles', text: 'Owners, admins, managers, agents, finance and read-only viewers, plus your own custom roles.' },
  { title: 'Agents see their own work', text: 'Agents see only their records, managers see their team, admins see everything.' },
  { title: 'Invitations by email', text: 'Nobody types passwords for anyone else: colleagues choose their own from a one-time link.' },
  { title: 'Several agencies, one login', text: 'People who work for more than one agency switch between them without a second account.' },
  { title: 'Account security', text: 'Signed-in devices, sign-in history, lockout after failed attempts, and sign out everywhere.' },
  { title: 'AI calling centre', text: 'AI voice calls to your leads, with summaries and transcripts saved to the lead.' },
  { title: 'Your own data', text: 'Each agency’s data is kept apart in its own database schema.' },
  { title: 'Free trial', text: 'Try everything on your plan before you pay.' },
]

export default function FeaturesPage() {
  return (
    <PublicLayout>
      <section style={p.section}>
        <h1 style={p.h1}>Features</h1>
        <p style={p.lead}>Everything an agency needs to win and close business, in one shared workspace.</p>
        <div style={p.grid}>
          {FEATURES.map(f => (
            <div key={f.title} style={p.card}>
              <h3 style={{ margin: '0 0 8px', fontSize: 17, color: '#0f172a' }}>{f.title}</h3>
              <p style={p.muted}>{f.text}</p>
            </div>
          ))}
        </div>
        <div style={{ marginTop: 32 }}>
          <Link to="/register" style={p.primary}>Start your free trial</Link>
        </div>
      </section>
    </PublicLayout>
  )
}
