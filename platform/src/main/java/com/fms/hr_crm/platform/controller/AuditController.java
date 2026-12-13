package com.fms.hr_crm.platform.controller;

import com.fms.hr_crm.platform.model.dto.AuditLogResponse;
import com.fms.hr_crm.platform.service.AuditService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/platform")
@Slf4j
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    /**
     * Returns platform audit logs. Optionally filter by tenantId and/or action code.
     *
     * <p>Example action codes: TENANT_CREATED, TENANT_SUSPENDED, ADMIN_PROVISIONED,
     * SUBSCRIPTION_UPDATED, LICENSE_UPDATED, PASSWORD_RESET, USER_UNLOCKED.
     */
    @GetMapping("/audit")
    public ResponseEntity<Page<AuditLogResponse>> getAuditLogs(
            @RequestParam(required = false) UUID tenantId,
            @RequestParam(required = false) String action,
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(auditService.getAuditLogs(tenantId, action, page, size));
    }
}
