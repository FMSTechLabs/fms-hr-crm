package com.fms.hr_crm.platform.billing.dto;

import com.fms.hr_crm.common.api.platform.TenantBillingApi.InvoiceView;

import java.util.UUID;

public record PlatformInvoiceView(UUID tenantId, String voidReason, InvoiceView invoice) {
}
