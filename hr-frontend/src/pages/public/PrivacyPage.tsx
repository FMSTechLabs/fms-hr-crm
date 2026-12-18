import PublicLayout from './PublicLayout'
import { publicStyles as p } from './publicStyles'

// Draft wording, to be reviewed by a lawyer before launch.
export default function PrivacyPage() {
  return (
    <PublicLayout>
      <article style={p.prose}>
        <h1 style={p.h2}>Privacy policy</h1>
        <p><em>Draft: this text is a placeholder until the final policy is published.</em></p>
        <h3>What we collect</h3>
        <p>When you register: your agency’s name, your name, business email, mobile number, country, time zone and
          currency. When you use the service: the records your team adds, and sign-in details such as time, device
          and network address, which we keep for security.</p>
        <h3>How we use it</h3>
        <p>To provide and secure the service, to send account emails such as activation and password links, and to
          bill your subscription. We never sell personal data.</p>
        <h3>Who can see it</h3>
        <p>Your agency’s data is kept apart from every other agency’s. Inside your agency, roles decide who sees
          what. Our staff reach your data only to support you or to keep the service running.</p>
        <h3>How long we keep it</h3>
        <p>For as long as your account is open. After you close it, we delete or anonymise your data within the
          period our policy states, unless the law needs us to keep it longer.</p>
        <h3>Your choices</h3>
        <p>You can ask for a copy of your data, a correction, or deletion from your account settings or by contacting
          us.</p>
      </article>
    </PublicLayout>
  )
}
