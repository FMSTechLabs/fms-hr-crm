package com.fms.hr_crm.platform.controller;

import com.fms.hr_crm.platform.model.dto.PlanRequest;
import com.fms.hr_crm.platform.model.dto.PlanResponse;
import com.fms.hr_crm.platform.plan.PlanAdminService;
import com.fms.hr_crm.platform.plan.PlanCatalogue;
import com.fms.hr_crm.platform.security.ContextUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

/** Plans, for platform staff: every plan, and creating or editing one. */
@RestController
@RequestMapping("/api/platform/plans")
@RequiredArgsConstructor
public class PlanController {

    private final PlanCatalogue catalogue;
    private final PlanAdminService adminService;

    @GetMapping
    public List<PlanResponse> list() {
        return catalogue.all();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PlanResponse create(@Valid @RequestBody PlanRequest request, @AuthenticationPrincipal ContextUser user) {
        return adminService.create(request, user.getEmail());
    }

    @PutMapping("/{id}")
    public PlanResponse update(@PathVariable UUID id, @Valid @RequestBody PlanRequest request,
                               @AuthenticationPrincipal ContextUser user) {
        return adminService.update(id, request, user.getEmail());
    }
}
