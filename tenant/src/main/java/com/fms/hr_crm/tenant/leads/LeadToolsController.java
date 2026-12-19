package com.fms.hr_crm.tenant.leads;

import com.fms.hr_crm.tenant.leads.LeadDuplicateService.DuplicateGroup;
import com.fms.hr_crm.tenant.leads.LeadImportService.Duplicates;
import com.fms.hr_crm.tenant.leads.LeadImportService.ImportReport;
import com.fms.hr_crm.tenant.model.dto.response.LeadResponse;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.service.LeadService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Working with many leads: CSV import and export, bulk assignment, finding and merging duplicates. */
@RestController
@RequestMapping("/api/tenant/admin/leads")
@RequiredArgsConstructor
public class LeadToolsController {

    private final LeadImportService importService;
    private final LeadExportService exportService;
    private final LeadDuplicateService duplicateService;
    private final LeadService leadService;

    public record BulkAssign(@NotEmpty List<UUID> leadIds, @NotNull UUID agentId) {
    }

    public record Merge(@NotNull UUID otherId) {
    }

    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportReport importCsv(@AuthenticationPrincipal TenantUser user,
                                  @RequestPart("file") MultipartFile file,
                                  @RequestParam(defaultValue = "false") boolean preview,
                                  @RequestParam(defaultValue = "SKIP") Duplicates duplicates,
                                  @RequestParam(required = false) UUID agentId) throws IOException {
        return importService.importCsv(user, file.getBytes(), preview, duplicates, agentId);
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportCsv(@AuthenticationPrincipal TenantUser user) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"leads-" + LocalDate.now() + ".csv\"")
                .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
                .body(exportService.exportCsv(user));
    }

    @PostMapping("/bulk-assign")
    public Map<String, Integer> bulkAssign(@AuthenticationPrincipal TenantUser user, @Valid @RequestBody BulkAssign request) {
        return Map.of("assigned", leadService.bulkAssign(user, request.leadIds(), request.agentId()));
    }

    @GetMapping("/duplicates")
    public List<DuplicateGroup> duplicates(@AuthenticationPrincipal TenantUser user) {
        return duplicateService.find(user);
    }

    @PostMapping("/{keepId}/merge")
    public LeadResponse merge(@AuthenticationPrincipal TenantUser user, @PathVariable UUID keepId,
                              @Valid @RequestBody Merge request) {
        return duplicateService.merge(user, keepId, request.otherId());
    }
}
