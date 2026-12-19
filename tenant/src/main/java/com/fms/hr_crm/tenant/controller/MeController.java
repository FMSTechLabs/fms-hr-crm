package com.fms.hr_crm.tenant.controller;

import com.fms.hr_crm.tenant.model.dto.response.MyAccessResponse;
import com.fms.hr_crm.tenant.security.TenantUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.TreeSet;

/** The signed-in tenant user's own access, for permission-aware navigation. */
@RestController
@RequestMapping("/api/tenant/me")
public class MeController {

    @GetMapping("/access")
    public MyAccessResponse access(@AuthenticationPrincipal TenantUser user) {
        return new MyAccessResponse(user.getRole(), new TreeSet<>(user.getPermissions()), user.getDataScope(),
                user.getAccess().customRoleId());
    }
}
