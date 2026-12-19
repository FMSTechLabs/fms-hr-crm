import PublicLayout from './PublicLayout'
import { publicStyles as p } from './publicStyles'

// Draft wording, to be reviewed by a lawyer before launch.
export default function TermsPage() {
  return (
    <PublicLayout>
      <article style={p.prose}>
        <h1 style={p.h2}>Terms of service</h1>
        <p><em>Draft: this text is a placeholder until the final terms are published.</em></p>
        <h3>1. The service</h3>
        <p>HR CRM is an online customer relationship management service for agencies. By registering an agency you
          agree to these terms on behalf of that agency.</p>
        <h3>2. Accounts</h3>
        <p>You are responsible for the people you invite and the roles you give them, and for keeping sign-in
          details private. Tell us straight away if you think an account has been misused.</p>
        <h3>3. Trial and subscription</h3>
        <p>New agencies start with a free trial. When it ends, continuing needs a paid subscription. Plan limits,
          such as the number of team members, apply while you use a plan.</p>
        <h3>4. Your data</h3>
        <p>The data you put into HR CRM stays yours. We process it only to provide the service, as described in the
          privacy policy. You can ask for an export of your data, or to close your account, at any time.</p>
        <h3>5. Acceptable use</h3>
        <p>Do not use the service to break the law, to send unsolicited messages, or to try to reach other
          agencies’ data.</p>
        <h3>6. Changes</h3>
        <p>We may change these terms; we will tell account owners about important changes before they apply.</p>
      </article>
    </PublicLayout>
  )
}
