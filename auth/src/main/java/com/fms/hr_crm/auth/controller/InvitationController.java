package com.fms.hr_crm.auth.controller;

import com.fms.hr_crm.auth.dto.AcceptInvitationRequest;
import com.fms.hr_crm.auth.dto.InvitationPreviewResponse;
import com.fms.hr_crm.auth.dto.InvitationTokenRequest;
import com.fms.hr_crm.auth.invitation.InvitationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Public endpoints of the accept-invitation page. The token travels in the body only. */
@RestController
@RequestMapping("/auth/invitations")
@RequiredArgsConstructor
public class InvitationController {

    private final InvitationService invitationService;

    @PostMapping("/preview")
    public InvitationPreviewResponse preview(@Valid @RequestBody InvitationTokenRequest request) {
        return invitationService.preview(request.token());
    }

    @PostMapping("/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void accept(@Valid @RequestBody AcceptInvitationRequest request) {
        invitationService.accept(request.token(), request.password(), request.acceptTerms());
    }
}
