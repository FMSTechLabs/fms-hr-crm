package com.fms.hr_crm.tenant.controller;

import com.fms.hr_crm.tenant.model.dto.request.AssignCustomRoleRequest;
import com.fms.hr_crm.tenant.model.dto.request.CustomRoleRequest;
import com.fms.hr_crm.tenant.model.dto.response.CustomRoleResponse;
import com.fms.hr_crm.tenant.model.dto.response.RoleCatalogueResponse;
import com.fms.hr_crm.tenant.model.dto.response.UserResponse;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.service.CustomRoleService;
import com.fms.hr_crm.tenant.service.UserManagementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Roles and permissions of the tenant: the built-in catalogue and the tenant's custom roles. */
@RestController
@RequestMapping("/api/tenant/admin")
@RequiredArgsConstructor
public class RoleController {

    private final CustomRoleService customRoleService;
    private final UserManagementService userManagementService;

    @GetMapping("/permissions")
    public RoleCatalogueResponse catalogue() {
        return customRoleService.catalogue();
    }

    @GetMapping("/roles")
    public List<CustomRoleResponse> list(@AuthenticationPrincipal TenantUser user) {
        return customRoleService.list(user.getTenantId());
    }

    @PostMapping("/roles")
    @ResponseStatus(HttpStatus.CREATED)
    public CustomRoleResponse create(@AuthenticationPrincipal TenantUser user, @Valid @RequestBody CustomRoleRequest request) {
        return customRoleService.create(user.getTenantId(), request);
    }

    @PutMapping("/roles/{roleId}")
    public CustomRoleResponse update(@AuthenticationPrincipal TenantUser user, @PathVariable UUID roleId,
                                     @Valid @RequestBody CustomRoleRequest request) {
        return customRoleService.update(user.getTenantId(), roleId, request);
    }

    @DeleteMapping("/roles/{roleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal TenantUser user, @PathVariable UUID roleId) {
        customRoleService.delete(user.getTenantId(), roleId);
    }

    /** Gives a user a custom role, or none. Needs USERS_UPDATE (a PUT under /users). */
    @PutMapping("/users/{userId}/custom-role")
    public UserResponse assign(@AuthenticationPrincipal TenantUser user, @PathVariable UUID userId,
                               @RequestBody AssignCustomRoleRequest request) {
        return userManagementService.setCustomRole(user.getTenantId(), userId, request.customRoleId());
    }
}
