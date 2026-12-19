import { BrowserRouter, Routes, Route, Navigate, useLocation } from 'react-router-dom'
import { AuthProvider, useAuth } from './context/AuthContext'
import Sidebar from './components/Sidebar'
import LoginPage from './pages/LoginPage'
import ChangePasswordPage from './pages/ChangePasswordPage'
import AcceptInvitationPage from './pages/AcceptInvitationPage'
import ForgotPasswordPage from './pages/ForgotPasswordPage'
import ResetPasswordPage from './pages/ResetPasswordPage'
import VerifyEmailPage from './pages/VerifyEmailPage'
import VerifyEmailBanner from './components/VerifyEmailBanner'
import ReadOnlyBanner from './components/ReadOnlyBanner'
import NotificationsPage from './pages/NotificationsPage'
import LeadDuplicatesPage from './pages/tenant/LeadDuplicatesPage'
import RecordDetailPage from './pages/tenant/RecordDetailPage'
import ReportsPage from './pages/tenant/ReportsPage'

// Platform pages
import PlatformDashboardPage from './pages/platform/PlatformDashboardPage'
import TenantsPage           from './pages/platform/TenantsPage'
import SubscriptionsPage     from './pages/platform/SubscriptionsPage'
import AuditPage             from './pages/platform/AuditPage'
import SupportPage           from './pages/platform/SupportPage'

// Tenant CRM pages
import TenantDashboardPage from './pages/tenant/TenantDashboardPage'
import TenantLeadsPage     from './pages/tenant/LeadsPage'
import TenantClientsPage   from './pages/tenant/ClientsPage'
import TenantPropertiesPage from './pages/tenant/PropertiesPage'
import TenantAppointmentsPage from './pages/tenant/AppointmentsPage'
import TenantDealsPage     from './pages/tenant/DealsPage'
import TenantTasksPage     from './pages/tenant/TasksPage'

// Tenant Admin pages
import UsersPage    from './pages/tenant/admin/UsersPage'
import TeamsPage    from './pages/tenant/admin/TeamsPage'
import SettingsPage from './pages/tenant/admin/SettingsPage'

// AI Calling Centre
import VoiceProvidersPage from './pages/tenant/voice/ProvidersPage'
import VoiceCompliancePage from './pages/tenant/voice/CompliancePage'
import CampaignsPage from './pages/tenant/voice/CampaignsPage'
import VoiceDashboardPage from './pages/tenant/voice/VoiceDashboardPage'
import NewCampaignPage from './pages/tenant/voice/NewCampaignPage'
import CampaignDetailPage from './pages/tenant/voice/CampaignDetailPage'
import CallHistoryPage    from './pages/tenant/voice/CallHistoryPage'
import CallDetailsPage    from './pages/tenant/voice/CallDetailsPage'
import ChooseOrganisationPage from './pages/ChooseOrganisationPage'
import { AccessProvider } from './auth/AccessContext'
import SecurityPage from './pages/SecurityPage'
import RolesPage from './pages/tenant/admin/RolesPage'
import LandingPage from './pages/public/LandingPage'
import AccountPage from './pages/tenant/account/AccountPage'
import RequestsPage from './pages/platform/RequestsPage'
import PlansPage from './pages/platform/PlansPage'
import PaymentsPage from './pages/platform/PaymentsPage'
import EmailDeliveryPage from './pages/platform/EmailDeliveryPage'
import BillingSettingsPage from './pages/platform/BillingSettingsPage'
import BillingPage from './pages/tenant/billing/BillingPage'
import FeaturesPage from './pages/public/FeaturesPage'
import PricingPage from './pages/public/PricingPage'
import RegisterPage from './pages/public/RegisterPage'
import TermsPage from './pages/public/TermsPage'
import PrivacyPage from './pages/public/PrivacyPage'

function AppRoutes() {
  const { user, loading } = useAuth()
  const { pathname } = useLocation()

  // opened from an email, whether or not someone is signed in on this browser
  const linkPages: Record<string, React.ReactElement> = {
    '/accept-invitation': <AcceptInvitationPage />,
    '/reset-password':    <ResetPasswordPage />,
    '/verify-email':      <VerifyEmailPage />,
  }
  if (linkPages[pathname]) {
    return linkPages[pathname]
  }

  // the public website, open whether or not someone is signed in
  const publicPages: Record<string, React.ReactElement> = {
    '/features': <FeaturesPage />,
    '/pricing':  <PricingPage />,
    '/register': <RegisterPage />,
    '/terms':    <TermsPage />,
    '/privacy':  <PrivacyPage />,
  }
  if (publicPages[pathname]) {
    return publicPages[pathname]
  }

  if (loading) {
    return (
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', minHeight: '100vh' }}>
        Loading…
      </div>
    )
  }

  if (!user) {
    return (
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/"      element={<LandingPage />} />
        <Route path="*"      element={<Navigate to="/login" replace />} />
      </Routes>
    )
  }

  const defaultPath = user.userType === 'PLATFORM' ? '/platform/dashboard' : '/tenant/dashboard'

  return (
    <AccessProvider>
    <div style={{ display: 'flex', minHeight: '100vh' }}>
      <Sidebar />
      <main style={{ flex: 1, background: '#f1f5f9', overflowY: 'auto' }}>
        {user.emailVerified === false && <VerifyEmailBanner />}
        {user.userType === 'TENANT' && <ReadOnlyBanner />}
        <Routes>
          <Route path="/" element={<Navigate to={defaultPath} replace />} />
          <Route path="/change-password" element={<ChangePasswordPage />} />
          <Route path="/choose-organisation" element={<ChooseOrganisationPage />} />
          <Route path="/account/security" element={<SecurityPage />} />
          <Route path="/notifications" element={<NotificationsPage />} />

          {/* ── Platform ──────────────────────────────────────────── */}
          <Route path="/platform/dashboard"     element={<PlatformDashboardPage />} />
          <Route path="/platform/tenants"       element={<TenantsPage />} />
          <Route path="/platform/subscriptions" element={<SubscriptionsPage />} />
          <Route path="/platform/audit"         element={<AuditPage />} />
          <Route path="/platform/support"       element={<SupportPage />} />
          <Route path="/platform/requests"      element={<RequestsPage />} />
          <Route path="/platform/plans"         element={<PlansPage />} />
          <Route path="/platform/billing"       element={<PaymentsPage />} />
          <Route path="/platform/emails"        element={<EmailDeliveryPage />} />
          <Route path="/platform/billing/settings" element={<BillingSettingsPage />} />

          {/* ── Tenant CRM ────────────────────────────────────────── */}
          <Route path="/tenant/dashboard"    element={<TenantDashboardPage />} />
          <Route path="/tenant/leads"        element={<TenantLeadsPage />} />
          <Route path="/tenant/leads/duplicates" element={<LeadDuplicatesPage />} />
          <Route path="/tenant/leads/:id"    element={<RecordDetailPage type="LEAD" />} />
          <Route path="/tenant/clients/:id"  element={<RecordDetailPage type="CLIENT" />} />
          <Route path="/tenant/reports"      element={<ReportsPage />} />
          <Route path="/tenant/properties/:id" element={<RecordDetailPage type="PROPERTY" />} />
          <Route path="/tenant/clients"      element={<TenantClientsPage />} />
          <Route path="/tenant/properties"   element={<TenantPropertiesPage />} />
          <Route path="/tenant/appointments" element={<TenantAppointmentsPage />} />
          <Route path="/tenant/deals"        element={<TenantDealsPage />} />
          <Route path="/tenant/tasks"        element={<TenantTasksPage />} />

          {/* ── Tenant Admin ──────────────────────────────────────── */}
          <Route path="/tenant/admin/users"    element={<UsersPage />} />
          <Route path="/tenant/admin/teams"    element={<TeamsPage />} />
          <Route path="/tenant/admin/roles"    element={<RolesPage />} />
          <Route path="/tenant/admin/settings" element={<SettingsPage />} />
          <Route path="/tenant/account"        element={<AccountPage />} />
          <Route path="/tenant/billing"        element={<BillingPage />} />

          {/* ── AI Calling Centre (admin) ─────────────────────────── */}
          <Route path="/tenant/voice/providers" element={<VoiceProvidersPage />} />
          <Route path="/tenant/voice/compliance" element={<VoiceCompliancePage />} />
          <Route path="/tenant/voice/dashboard" element={<VoiceDashboardPage />} />
          <Route path="/tenant/voice/campaigns" element={<CampaignsPage />} />
          <Route path="/tenant/voice/campaigns/new" element={<NewCampaignPage />} />
          <Route path="/tenant/voice/campaigns/:id" element={<CampaignDetailPage />} />
          <Route path="/tenant/voice/calls"     element={<CallHistoryPage />} />
          <Route path="/tenant/voice/calls/:callId" element={<CallDetailsPage />} />

          <Route path="*" element={<Navigate to={defaultPath} replace />} />
        </Routes>
      </main>
    </div>
    </AccessProvider>
  )
}

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <AppRoutes />
      </AuthProvider>
    </BrowserRouter>
  )
}
