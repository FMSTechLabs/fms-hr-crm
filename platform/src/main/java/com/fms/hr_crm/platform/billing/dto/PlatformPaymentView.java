package com.fms.hr_crm.platform.billing.dto;

import com.fms.hr_crm.common.api.platform.TenantBillingApi.PaymentView;

import java.util.UUID;

/** A payment with its tenant, for the platform's verification queue. */
public record PlatformPaymentView(UUID tenantId, String tenantName, PaymentView payment) {
}
