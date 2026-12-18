package com.fms.hr_crm.platform.billing.dto;

import com.fms.hr_crm.common.api.platform.TenantBillingApi.SubscriptionView;

import java.util.UUID;

public record PlatformSubscriptionView(UUID tenantId, String tenantName, SubscriptionView subscription) {
}
