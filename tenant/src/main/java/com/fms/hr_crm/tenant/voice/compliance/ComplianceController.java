package com.fms.hr_crm.tenant.voice.compliance;

import com.fms.hr_crm.tenant.security.TenantUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Calling hours, retention and the do-not-call list of the signed-in agency. */
@RestController
@RequestMapping("/api/tenant/voice/compliance")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('AI_SETTINGS_MANAGE')")
public class ComplianceController {

    private final ComplianceService compliance;

    public record AddNumberRequest(String phone, SuppressionReason reason, String note) {
    }

    @GetMapping("/rules")
    public CallingRulesView rules(@AuthenticationPrincipal TenantUser user) {
        return compliance.rules(user.getTenantId());
    }

    @PutMapping("/rules")
    public CallingRulesView saveRules(@AuthenticationPrincipal TenantUser user, @RequestBody CallingRulesView request) {
        return compliance.saveRules(user, request);
    }

    @GetMapping("/do-not-call")
    public List<SuppressedNumberView> list(@AuthenticationPrincipal TenantUser user) {
        return compliance.listSuppressed(user.getTenantId());
    }

    @PostMapping("/do-not-call")
    @ResponseStatus(HttpStatus.CREATED)
    public SuppressedNumberView add(@AuthenticationPrincipal TenantUser user, @RequestBody AddNumberRequest request) {
        return compliance.addSuppressed(user, request.phone(), request.reason(), request.note());
    }

    @DeleteMapping("/do-not-call/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal TenantUser user, @PathVariable UUID id) {
        compliance.removeSuppressed(user, id);
    }
}
