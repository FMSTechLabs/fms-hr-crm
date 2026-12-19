package com.fms.hr_crm.platform.controller;

import com.fms.hr_crm.platform.account.AccountRequestService;
import com.fms.hr_crm.platform.model.dto.AccountRequestResponse;
import com.fms.hr_crm.platform.model.dto.HandleAccountRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Customers' support, data export and cancellation requests, for the platform team. */
@RestController
@RequestMapping("/api/platform/account-requests")
@RequiredArgsConstructor
public class AccountRequestController {

    private final AccountRequestService service;

    @GetMapping
    public Page<AccountRequestResponse> list(@RequestParam(defaultValue = "true") boolean openOnly,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "50") int size) {
        return service.forPlatform(openOnly, page, size);
    }

    @PutMapping("/{id}")
    public AccountRequestResponse handle(@PathVariable UUID id, @Valid @RequestBody HandleAccountRequest request,
                                         Authentication auth) {
        return service.handle(id, request.status(), request.resolutionNote(), auth.getName());
    }
}
