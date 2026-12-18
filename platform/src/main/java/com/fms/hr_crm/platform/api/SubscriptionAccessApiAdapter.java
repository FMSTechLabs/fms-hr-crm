package com.fms.hr_crm.platform.api;

import com.fms.hr_crm.common.api.platform.SubscriptionAccess;
import com.fms.hr_crm.common.api.platform.SubscriptionAccessApi;
import com.fms.hr_crm.platform.billing.SubscriptionAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class SubscriptionAccessApiAdapter implements SubscriptionAccessApi {

    private final SubscriptionAccessService accessService;

    @Override
    public SubscriptionAccess access(UUID tenantId) {
        return accessService.access(tenantId);
    }
}
