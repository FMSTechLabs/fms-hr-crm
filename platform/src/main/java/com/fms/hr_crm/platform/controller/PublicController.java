package com.fms.hr_crm.platform.controller;

import com.fms.hr_crm.platform.model.dto.PlanResponse;
import com.fms.hr_crm.platform.model.dto.RegistrationRequest;
import com.fms.hr_crm.platform.model.dto.RegistrationResponse;
import com.fms.hr_crm.platform.plan.PlanCatalogue;
import com.fms.hr_crm.platform.registration.RegistrationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The public website's API: plans for the pricing page, and agency sign-up. No sign-in needed. */
@RestController
@RequestMapping("/api/public")
@RequiredArgsConstructor
public class PublicController {

    private final PlanCatalogue planCatalogue;
    private final RegistrationService registrationService;

    @GetMapping("/plans")
    public List<PlanResponse> plans() {
        return planCatalogue.offered();
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public RegistrationResponse register(@Valid @RequestBody RegistrationRequest request) {
        return registrationService.register(request);
    }

    @GetMapping("/registrations/{registrationKey}")
    public RegistrationResponse registration(@PathVariable String registrationKey) {
        return registrationService.status(registrationKey);
    }
}
