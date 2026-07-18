package com.fms.hr_crm.platform.controller;

import com.fms.hr_crm.platform.model.dto.TenantResponse;
import com.fms.hr_crm.platform.model.dto.UpdateSubscriptionRequest;
import com.fms.hr_crm.platform.model.entity.TenantPlan;
import com.fms.hr_crm.platform.security.ContextUser;
import com.fms.hr_crm.platform.service.SubscriptionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/platform")
@RequiredArgsConstructor
public class SubscriptionController {

    private final SubscriptionService subscriptionService;

    @GetMapping("/subscriptions")
    public ResponseEntity<Page<TenantResponse>> listSubscriptions(
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(subscriptionService.listSubscriptions(page, size));
    }

    @PutMapping("/tenants/{id}/subscription")
    public ResponseEntity<TenantResponse> updateSubscription(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateSubscriptionRequest request,
            @AuthenticationPrincipal ContextUser currentUser) {
        return ResponseEntity.ok(subscriptionService.updateSubscription(id, request, currentUser.getEmail()));
    }

    @PutMapping("/tenants/{id}/subscription/renew")
    public ResponseEntity<TenantResponse> renew(
            @PathVariable UUID id,
            @RequestParam int months,
            @AuthenticationPrincipal ContextUser currentUser) {
        return ResponseEntity.ok(subscriptionService.renew(id, months, currentUser.getEmail()));
    }

    @PutMapping("/tenants/{id}/subscription/cancel")
    public ResponseEntity<TenantResponse> cancel(
            @PathVariable UUID id,
            @AuthenticationPrincipal ContextUser currentUser) {
        return ResponseEntity.ok(subscriptionService.cancel(id, currentUser.getEmail()));
    }

    @PutMapping("/tenants/{id}/subscription/upgrade")
    public ResponseEntity<TenantResponse> upgrade(
            @PathVariable UUID id,
            @RequestParam TenantPlan plan,
            @AuthenticationPrincipal ContextUser currentUser) {
        return ResponseEntity.ok(subscriptionService.upgrade(id, plan, currentUser.getEmail()));
    }

    @PutMapping("/tenants/{id}/subscription/downgrade")
    public ResponseEntity<TenantResponse> downgrade(
            @PathVariable UUID id,
            @RequestParam TenantPlan plan,
            @AuthenticationPrincipal ContextUser currentUser) {
        return ResponseEntity.ok(subscriptionService.downgrade(id, plan, currentUser.getEmail()));
    }
}
