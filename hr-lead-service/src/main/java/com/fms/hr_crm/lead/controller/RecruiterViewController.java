package com.fms.hr_crm.lead.controller;

import com.fms.hr_crm.lead.model.dto.RecruiterRequest;
import com.fms.hr_crm.lead.model.dto.RecruiterResponse;
import com.fms.hr_crm.lead.security.UserPrincipal;
import com.fms.hr_crm.lead.service.RecruiterService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * REST API for recruiter management.
 * Previously a Thymeleaf view controller — now returns JSON for the React SPA.
 */
@RestController
@RequestMapping("/api/recruiters")
@RequiredArgsConstructor
@Slf4j
public class RecruiterViewController {

    private final RecruiterService recruiterService;

    private UUID tenantId(UserPrincipal user) {
        return user != null ? user.getTenantId()
                            : UUID.fromString("00000000-0000-0000-0000-000000000001");
    }

    /** GET /api/recruiters?page=0 — paginated list */
    @GetMapping
    public ResponseEntity<Page<RecruiterResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @AuthenticationPrincipal UserPrincipal user) {

        var pageable = PageRequest.of(page, 20, Sort.by("createdAt").descending());
        return ResponseEntity.ok(recruiterService.findAll(tenantId(user), pageable));
    }

    /** POST /api/recruiters — create a recruiter */
    @PostMapping
    public ResponseEntity<RecruiterResponse> create(
            @RequestBody RecruiterRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        try {
            var recruiter = recruiterService.create(request, tenantId(user));
            log.info("Recruiter '{}' created", request.name());
            return ResponseEntity.status(HttpStatus.CREATED).body(recruiter);
        } catch (Exception ex) {
            log.warn("Failed to create recruiter: {}", ex.getMessage());
            return ResponseEntity.badRequest().build();
        }
    }

    /** POST /api/recruiters/{id}/deactivate */
    @PostMapping("/{id}/deactivate")
    public ResponseEntity<Void> deactivate(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal user) {
        try {
            recruiterService.deactivate(id, tenantId(user));
            log.info("Recruiter {} deactivated", id);
            return ResponseEntity.noContent().build();
        } catch (Exception ex) {
            log.warn("Failed to deactivate recruiter {}: {}", id, ex.getMessage());
            return ResponseEntity.badRequest().build();
        }
    }

    /** GET /api/recruiters/search?name=... — autocomplete */
    @GetMapping("/search")
    public ResponseEntity<List<RecruiterResponse>> search(
            @RequestParam(defaultValue = "") String name,
            @AuthenticationPrincipal UserPrincipal user) {

        if (name.isEmpty()) {
            return ResponseEntity.ok(List.of());
        }
        return ResponseEntity.ok(recruiterService.searchByName(tenantId(user), name));
    }
}
