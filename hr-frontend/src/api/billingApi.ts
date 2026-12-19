import api from './axios'

export type SubscriptionStatus = 'TRIAL' | 'ACTIVE' | 'PAST_DUE' | 'GRACE_PERIOD' | 'SUSPENDED' | 'CANCELLED' | 'EXPIRED'

export interface SubscriptionView {
  status: SubscriptionStatus
  planCode: string
  planName: string
  billingCycle: 'MONTHLY' | 'ANNUAL'
  trialEndsAt: string | null
  currentPeriodEnd: string | null
  graceEndsAt: string | null
  accessEndsAt: string | null
  writable: boolean
  message: string | null
}

export interface InvoiceView {
  id: string
  number: string
  status: 'AWAITING_PAYMENT' | 'PAID' | 'VOID' | 'REFUNDED'
  purpose: string
  planCode: string
  planName: string
  billingCycle: string
  periodStart: string | null
  periodEnd: string | null
  currency: string
  subtotal: number
  discount: number
  discountReason: string | null
  taxName: string | null
  taxRate: number
  taxAmount: number
  total: number
  issuedAt: string
  dueAt: string | null
  paidAt: string | null
  customerName: string
}

export interface PaymentInstructions {
  gateway: string
  payee: string | null
  payeeName: string | null
  paymentLink: string | null
  showQr: boolean
  amount: number
  currency: string
  note: string
}

export interface PaymentView {
  id: string
  invoiceId: string
  invoiceNumber: string
  gateway: string
  status: 'PENDING_VERIFICATION' | 'CONFIRMED' | 'REJECTED' | 'REFUNDED'
  reference: string
  amount: number
  currency: string
  paidOn: string | null
  submittedAt: string
  submittedBy: string | null
  rejectionReason: string | null
  verifiedAt: string | null
}

export interface BillingOverview {
  subscription: SubscriptionView
  openInvoice: InvoiceView | null
  instructions: PaymentInstructions | null
  pendingPayment: PaymentView | null
}

const T = '/api/tenant/billing'
export const getBillingOverview = () => api.get<BillingOverview>(`${T}/overview`).then(r => r.data)
export const getInvoices = () => api.get<InvoiceView[]>(`${T}/invoices`).then(r => r.data)
export const choosePlan = (plan: string, billingCycle: 'MONTHLY' | 'ANNUAL') =>
  api.post<InvoiceView>(`${T}/plan`, { plan, billingCycle }).then(r => r.data)
export const reportPayment = (invoiceId: string, reference: string, paidOn: string) =>
  api.post<PaymentView>(`${T}/invoices/${invoiceId}/payments`, { reference, paidOn }).then(r => r.data)
export interface UsageMeter { key: string; label: string; used: number; limit: number | null; percent: number | null; warning: boolean }
export const getUsage = () => api.get<UsageMeter[]>(`${T}/usage`).then(r => r.data)
export const cancelSubscription = () => api.post<SubscriptionView>(`${T}/cancel`).then(r => r.data)
export const resumeSubscription = () => api.post<SubscriptionView>(`${T}/resume`).then(r => r.data)

/** Saves a file the API returns (an invoice PDF, a CSV export) under the given name. */
export async function downloadPdf(url: string, fileName: string) {
  const { data } = await api.get(url, { responseType: 'blob' })
  const href = URL.createObjectURL(data as Blob)
  const a = document.createElement('a')
  a.href = href
  a.download = fileName
  a.click()
  URL.revokeObjectURL(href)
}
export const downloadInvoice = (i: InvoiceView) => downloadPdf(`${T}/invoices/${i.id}/pdf`, `${i.number}.pdf`)

// ── platform staff ───────────────────────────────────────────────────────────
const P = '/api/platform/billing'
export interface PlatformPaymentView { tenantId: string; tenantName: string; payment: PaymentView }
export interface PlatformInvoiceView { tenantId: string; voidReason: string | null; invoice: InvoiceView }
export interface PlatformSubscriptionView { tenantId: string; tenantName: string; subscription: SubscriptionView }
export interface BillingSettings {
  upiId: string | null; payeeName: string | null; qrEnabled: boolean; graceDays: number; expireAfterDays: number
  renewalNoticeDays: number; trialNoticeDays: number; invoicePrefix: string
  sellerName: string | null; sellerAddress: string | null; sellerTaxId: string | null
}
export interface TaxRule { country: string; taxName: string; rate: number }

export const getPlatformPayments = (status = 'PENDING_VERIFICATION') =>
  api.get<PlatformPaymentView[]>(`${P}/payments`, { params: { status } }).then(r => r.data)
export const confirmPayment = (id: string) => api.post<PaymentView>(`${P}/payments/${id}/confirm`).then(r => r.data)
export const rejectPayment = (id: string, reason: string) =>
  api.post<PaymentView>(`${P}/payments/${id}/reject`, { reason }).then(r => r.data)
export const getPlatformInvoices = (status?: string) =>
  api.get<{ content: PlatformInvoiceView[] }>(`${P}/invoices`, { params: { status, size: 100 } }).then(r => r.data.content)
export const downloadPlatformInvoice = (i: InvoiceView) => downloadPdf(`${P}/invoices/${i.id}/pdf`, `${i.number}.pdf`)
export const getPlatformSubscriptions = () =>
  api.get<{ content: PlatformSubscriptionView[] }>(`${P}/subscriptions`, { params: { size: 100 } }).then(r => r.data.content)
export const getBillingSettings = () => api.get<BillingSettings>(`${P}/settings`).then(r => r.data)
export const saveBillingSettings = (s: BillingSettings) => api.put<BillingSettings>(`${P}/settings`, s).then(r => r.data)
export const getTaxRules = () => api.get<TaxRule[]>(`${P}/tax-rules`).then(r => r.data)
export const saveTaxRules = (rules: TaxRule[]) => api.put<TaxRule[]>(`${P}/tax-rules`, rules).then(r => r.data)
export interface UsageRow {
  tenantId: string; tenantName: string; planCode: string | null; date: string; users: number; recruiters: number
  viewers: number; teams: number; aiMinutes: number; aiCalls: number
  limits: { maxUsers: number | null; maxTeams: number | null; aiMinutesPerMonth: number | null; aiCallsPerMonth: number | null }
}
export const getUsageReport = () => api.get<UsageRow[]>(`${P}/usage`).then(r => r.data)
export const runDailyBilling = () => api.post(`${P}/run-daily`).then(r => r.data)

export const money = (currency: string, amount: number) =>
  new Intl.NumberFormat(undefined, { style: 'currency', currency, maximumFractionDigits: 2 }).format(amount)
export const day = (iso: string | null) => (iso ? new Date(iso).toLocaleDateString() : '–')
export const STATUS_LABEL: Record<SubscriptionStatus, string> = {
  TRIAL: 'Free trial', ACTIVE: 'Active', PAST_DUE: 'Payment overdue', GRACE_PERIOD: 'Trial ended',
  SUSPENDED: 'Read-only', CANCELLED: 'Cancelled', EXPIRED: 'Ended',
}
