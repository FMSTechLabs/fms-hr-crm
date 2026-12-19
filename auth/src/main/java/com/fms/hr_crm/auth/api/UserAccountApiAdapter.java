package com.fms.hr_crm.auth.api;

import com.fms.hr_crm.auth.invitation.InvitationService;
import com.fms.hr_crm.auth.password.PasswordChangeService;
import com.fms.hr_crm.common.api.auth.InviteUserRequest;
import com.fms.hr_crm.common.api.auth.InviteUserResponse;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.auth.dto.RegisterRequest;
import com.fms.hr_crm.auth.entity.UserStatus;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.service.AuthService;
import com.fms.hr_crm.common.api.auth.RegisterUserRequest;
import com.fms.hr_crm.common.api.auth.RegisterUserResponse;
import com.fms.hr_crm.common.api.auth.ResetPasswordRequest;
import com.fms.hr_crm.common.api.auth.SetUserStatusRequest;
import com.fms.hr_crm.common.api.auth.UnlockUserRequest;
import com.fms.hr_crm.common.api.auth.UserAccountApi;
import com.fms.hr_crm.common.model.UserRole;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.stream.Collectors;

/**
 * In-process implementation of {@link UserAccountApi} for the other modules.
 * <p>
 * The caller is the user signed in on the current request (the platform or tenant admin doing the
 * provisioning), so {@link AuthService} applies the same "who may create whom" rules as the
 * {@code /auth/register} endpoint. Requests are validated like the REST body would be.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UserAccountApiAdapter implements UserAccountApi {

    private final AuthService authService;
    private final InvitationService invitationService;
    private final PasswordChangeService passwordChangeService;
    private final UserRepository userRepository;
    private final Validator validator;

    @Override
    public java.util.Optional<java.util.UUID> findUserIdByEmail(String email) {
        return userRepository.findByEmail(email).map(com.fms.hr_crm.auth.entity.User::getId);
    }

    @Override
    public RegisterUserResponse registerUser(RegisterUserRequest request) {
        var registerRequest = new RegisterRequest(
                request.email(),
                request.password(),
                request.firstName(),
                request.lastName(),
                request.role() != null ? UserRole.parse(request.role()) : null,
                request.userType() != null ? UserType.valueOf(request.userType()) : null,
                request.tenantId(),
                request.tenantName());
        validate(registerRequest);
        var caller = currentCallerEmail();
        log.debug("Module call: register {} as {} (by {})", request.email(), request.role(), caller);
        return new RegisterUserResponse(authService.register(registerRequest, caller).userId());
    }

    @Override
    public InviteUserResponse inviteUser(InviteUserRequest request) {
        validate(request);
        var caller = currentCallerEmail();
        log.debug("Module call: invite {} as {} (by {})", request.email(), request.role(), caller);
        return invitationService.invite(request, caller);
    }

    @Override
    public InviteUserResponse inviteFirstOwner(java.util.UUID tenantId, String email, String firstName,
                                               String lastName, String createdBy) {
        return invitationService.inviteFirstOwner(tenantId, email, firstName, lastName, createdBy);
    }

    @Override
    public boolean mayOwnNewTenant(String email) {
        return invitationService.mayOwnNewTenant(email);
    }

    @Override
    public InviteUserResponse resendInvitation(java.util.UUID userId) {
        return invitationService.resend(userId, currentCallerEmail());
    }

    @Override
    public void acceptInvitationForSeed(java.util.UUID userId, String password) {
        invitationService.acceptForSeed(userId, password);
    }

    @Override
    public void revokeInvitation(java.util.UUID userId) {
        invitationService.revoke(userId, currentCallerEmail());
    }

    @Override
    public void setUserRole(java.util.UUID userId, String role) {
        authService.setUserRole(userId, UserRole.parse(role), currentCallerEmail());
    }

    @Override
    public void deleteUser(java.util.UUID userId) {
        authService.deleteUser(userId, currentCallerEmail());
    }

    @Override
    public void adminResetPassword(ResetPasswordRequest request) {
        validate(request);
        passwordChangeService.adminReset(request.email(), request.newPassword());
    }

    @Override
    public void unlockUser(UnlockUserRequest request) {
        validate(request);
        authService.unlockUser(request.email());
    }

    @Override
    public void setUserStatus(SetUserStatusRequest request) {
        validate(request);
        authService.setUserStatus(request.userId(), UserStatus.parse(request.status()), currentCallerEmail());
    }

    private String currentCallerEmail() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("No signed-in user for this request");
        }
        // every module's principal implements Principal / UserDetails with the email as its name
        return authentication.getName();
    }

    private <T> void validate(T request) {
        var violations = validator.validate(request);
        if (!violations.isEmpty()) {
            throw new IllegalArgumentException(violations.stream()
                    .map(v -> v.getPropertyPath() + " " + v.getMessage())
                    .sorted()
                    .collect(Collectors.joining(", ")));
        }
    }
}
