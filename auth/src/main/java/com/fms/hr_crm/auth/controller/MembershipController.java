package com.fms.hr_crm.auth.controller;

import com.fms.hr_crm.auth.dto.ClientInfo;
import com.fms.hr_crm.auth.dto.LoginResponse;
import com.fms.hr_crm.auth.dto.MembershipInfo;
import com.fms.hr_crm.auth.dto.SwitchTenantRequest;
import com.fms.hr_crm.auth.security.CurrentSession;
import com.fms.hr_crm.auth.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** The organisations a signed-in user belongs to, and moving between them. */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class MembershipController {

    private final AuthService authService;

    @GetMapping("/memberships")
    public List<MembershipInfo> memberships(Authentication authentication) {
        var token = CurrentSession.of(authentication);
        return authService.memberships(token.userId(), token.tenantId());
    }

    /** A new session in another of the user's organisations; the current session ends. */
    @PostMapping("/switch-tenant")
    public LoginResponse switchTenant(@Valid @RequestBody SwitchTenantRequest request, Authentication authentication,
                                      HttpServletRequest http) {
        var token = CurrentSession.of(authentication);
        var client = new ClientInfo(http.getRemoteAddr(), http.getHeader("User-Agent"));
        return authService.switchTenant(token.userId(), token.sessionId(), request.tenantId(), client);
    }
}
