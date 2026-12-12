package com.fms.hr_crm.common.client.auth;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Shared Feign client for hr-auth-service.
 * Used by any service that needs to provision or manage users
 * (e.g. hr-platform-service, hr-tenant-service).
 */
@FeignClient(name = "hr-auth-service", url = "${services.auth-service.url:http://localhost:8086}")
public interface AuthServiceClient {

    /**
     * Provision a new user (e.g. initial TENANT_ADMIN on tenant creation).
     * The caller's JWT is forwarded; auth-service only accepts PLATFORM_ADMIN or TENANT_ADMIN callers.
     */
    @PostMapping("/auth/register")
    RegisterUserResponse registerUser(@RequestBody RegisterUserRequest request);

    /**
     * Platform admin resets any user's password without requiring the current password.
     * Requires POST /auth/admin/reset-password in auth-service.
     */
    @PostMapping("/auth/admin/reset-password")
    void adminResetPassword(@RequestBody ResetPasswordRequest request);

    /**
     * Unlocks a suspended or inactive user account, setting their status to ACTIVE.
     * Requires POST /auth/admin/unlock-user in auth-service.
     */
    @PostMapping("/auth/admin/unlock-user")
    void unlockUser(@RequestBody UnlockUserRequest request);
}