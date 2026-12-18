import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import PublicLayout from './PublicLayout'
import { publicStyles as p } from './publicStyles'
import { formatLimit, formatPrice, getPlans, type Plan } from '../../api/publicApi'

// sales address for plans sold by us (set per environment in .env.*; not a secret)
const SALES_EMAIL = import.meta.env.VITE_SALES_EMAIL as string | undefined

export default function PricingPage() {
  const [plans, setPlans] = useState<Plan[]>([])
  const [error, setError] = useState('')

  useEffect(() => {
    getPlans().then(setPlans).catch(() => setError('Plans could not be loaded. Please try again shortly.'))
  }, [])

  return (
    <PublicLayout>
      <section style={p.section}>
        <h1 style={p.h1}>Pricing</h1>
        <p style={p.lead}>Every plan starts with a free trial. No card needed to start.</p>
        {error && <p style={{ color: '#b91c1c' }}>{error}</p>}
        <div style={p.grid}>
          {plans.map(plan => (
            <div key={plan.code} style={{ ...p.card, borderColor: plan.highlighted ? '#2563eb' : '#e2e8f0',
                                         borderWidth: plan.highlighted ? 2 : 1, display: 'flex', flexDirection: 'column' }}>
              {plan.highlighted && <div style={badge}>Most popular</div>}
              <h3 style={{ margin: '0 0 4px', fontSize: 20, color: '#0f172a' }}>{plan.name}</h3>
              <p style={{ ...p.muted, margin: '0 0 16px' }}>{plan.description}</p>
              <div style={{ fontSize: 30, fontWeight: 700, color: '#0f172a' }}>
                {formatPrice(plan)}
                {plan.monthlyPrice != null && <span style={{ fontSize: 14, fontWeight: 400, color: '#64748b' }}> / month</span>}
              </div>
              <ul style={{ ...p.muted, paddingLeft: 18, flex: 1 }}>
                <li>{formatLimit(plan.maxRecruiters)} team members</li>
                <li>{formatLimit(plan.maxViewers)} read-only viewers</li>
                <li>{plan.storageLimitMb == null ? 'Unlimited' : `${Math.round(plan.storageLimitMb / 1024)} GB`} storage</li>
                {plan.features.map(f => <li key={f}>{f}</li>)}
              </ul>
              {plan.selfService
                ? <Link to={`/register?plan=${plan.code}`} style={{ ...p.primary, textAlign: 'center' }}>Start free trial</Link>
                : SALES_EMAIL
                  ? <a href={`mailto:${SALES_EMAIL}?subject=Enterprise%20plan`} style={{ ...p.secondary, textAlign: 'center' }}>Contact us</a>
                  : <span style={{ ...p.muted, textAlign: 'center' }}>Start on another plan and ask us to move you</span>}
            </div>
          ))}
        </div>
      </section>
    </PublicLayout>
  )
}

const badge: React.CSSProperties = {
  alignSelf: 'flex-start', background: '#dbeafe', color: '#1d4ed8', fontSize: 12, fontWeight: 600,
  padding: '2px 8px', borderRadius: 999, marginBottom: 8,
}
