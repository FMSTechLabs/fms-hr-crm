package com.fms.hr_crm.tenant.controller;

import com.fms.hr_crm.common.api.platform.TenantAccountApi.AccountRequestView;
import com.fms.hr_crm.common.api.platform.TenantAccountApi.AuditEntry;
import com.fms.hr_crm.tenant.account.AccountOverviewService;
import com.fms.hr_crm.tenant.account.AccountRequestsService;
import com.fms.hr_crm.tenant.account.NotificationSettingsService;
import com.fms.hr_crm.tenant.model.dto.account.AccountOverviewResponse;
import com.fms.hr_crm.tenant.model.dto.account.CreateAccountRequest;
import com.fms.hr_crm.tenant.model.dto.account.NotificationSettingsDto;
import com.fms.hr_crm.tenant.security.TenantUser;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** The customer's account area: subscription and usage, notification settings, requests, audit history. */
@RestController
@RequestMapping("/api/tenant/account")
@RequiredArgsConstructor
public class AccountController {

    private final AccountOverviewService overviewService;
    private final NotificationSettingsService notificationSettingsService;
    private final AccountRequestsService requestsService;

    @GetMapping("/overview")
    public AccountOverviewResponse overview(@AuthenticationPrincipal TenantUser user) {
        return overviewService.overview(user.getTenantId());
    }

    @GetMapping("/notification-settings")
    public NotificationSettingsDto notificationSettings(@AuthenticationPrincipal TenantUser user) {
        return notificationSettingsService.get(user.getTenantId());
    }

    @PutMapping("/notification-settings")
    public NotificationSettingsDto updateNotificationSettings(@AuthenticationPrincipal TenantUser user,
                                                              @Valid @RequestBody NotificationSettingsDto request) {
        return notificationSettingsService.update(user.getTenantId(), request, user.getEmail());
    }

    @GetMapping("/requests")
    public List<AccountRequestView> requests(@AuthenticationPrincipal TenantUser user) {
        return requestsService.list(user.getTenantId());
    }

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountRequestView createRequest(@AuthenticationPrincipal TenantUser user,
                                            @Valid @RequestBody CreateAccountRequest request) {
        return requestsService.create(user, request);
    }

    @PostMapping("/requests/{id}/withdraw")
    public AccountRequestView withdraw(@AuthenticationPrincipal TenantUser user, @PathVariable UUID id) {
        return requestsService.withdraw(user, id);
    }

    @GetMapping("/audit")
    public List<AuditEntry> audit(@AuthenticationPrincipal TenantUser user,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "50") int size) {
        return requestsService.auditHistory(user.getTenantId(), page, size);
    }
}
