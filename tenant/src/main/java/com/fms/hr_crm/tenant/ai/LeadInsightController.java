package com.fms.hr_crm.tenant.ai;

import com.fms.hr_crm.tenant.model.dto.response.LeadResponse;
import com.fms.hr_crm.tenant.security.TenantUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/** AI score and next-step suggestion for a lead. Permissions: see TenantEndpointPermissions. */
@RestController
@RequestMapping("/api/tenant/agent/leads")
@RequiredArgsConstructor
public class LeadInsightController {

    private final LeadInsightService insights;

    @GetMapping("/ai-insight/available")
    public Map<String, Boolean> available() {
        return Map.of("available", insights.available());
    }

    /** Queues a fresh score; the answer appears on the lead when ready (202). */
    @PostMapping("/{id}/ai-insight")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public LeadResponse request(@AuthenticationPrincipal TenantUser user, @PathVariable UUID id) {
        return insights.request(user, id);
    }
}
