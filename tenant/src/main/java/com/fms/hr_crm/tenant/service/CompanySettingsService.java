package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.account.TenantAuditRecorder;
import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.dto.request.CreateOfficeLocationRequest;
import com.fms.hr_crm.tenant.model.dto.request.UpdateCompanySettingsRequest;
import com.fms.hr_crm.tenant.model.dto.response.CompanySettingsResponse;
import com.fms.hr_crm.tenant.model.dto.response.OfficeLocationResponse;
import com.fms.hr_crm.tenant.model.entity.CompanySettings;
import com.fms.hr_crm.tenant.model.entity.OfficeLocation;
import com.fms.hr_crm.tenant.repository.CompanySettingsRepository;
import com.fms.hr_crm.tenant.repository.OfficeLocationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class CompanySettingsService {

    private final CompanySettingsRepository settingsRepository;
    private final OfficeLocationRepository officeLocationRepository;
    private final TenantAuditRecorder audit;

    public CompanySettingsResponse getSettings(UUID tenantId) {
        log.debug("Getting company settings for tenant {}", tenantId);
        var settings = settingsRepository.findByTenantId(tenantId)
                .orElseGet(() -> settingsRepository.save(CompanySettings.builder().tenantId(tenantId).build()));
        return CompanySettingsResponse.from(settings);
    }

    @Transactional
    public CompanySettingsResponse updateSettings(UUID tenantId, UpdateCompanySettingsRequest request) {
        log.info("Updating company settings for tenant {}", tenantId);
        var settings = settingsRepository.findByTenantId(tenantId)
                .orElseGet(() -> CompanySettings.builder().tenantId(tenantId).build());
        if (request.companyName() != null) settings.setCompanyName(request.companyName());
        if (request.logoUrl() != null) settings.setLogoUrl(request.logoUrl());
        if (request.timezone() != null) settings.setTimezone(request.timezone());
        if (request.currency() != null) settings.setCurrency(request.currency());
        if (request.leadSources() != null) settings.setLeadSources(request.leadSources());
        var saved = settingsRepository.save(settings);
        audit.record(tenantId, "COMPANY_SETTINGS_UPDATED", "Company settings updated");
        return CompanySettingsResponse.from(saved);
    }

    /**
     * Creates the company settings of a new tenant from what its customer entered at registration. Does nothing when
     * settings exist already, so a retried provisioning step never overwrites the owner's changes.
     */
    @Transactional
    public void applyDefaults(UUID tenantId, String companyName, String timezone, String currency) {
        if (settingsRepository.findByTenantId(tenantId).isPresent()) {
            log.debug("Company settings of tenant {} exist already", tenantId);
            return;
        }
        var settings = CompanySettings.builder().tenantId(tenantId).companyName(companyName).build();
        if (timezone != null && !timezone.isBlank()) settings.setTimezone(timezone);
        if (currency != null && !currency.isBlank()) settings.setCurrency(currency);
        settingsRepository.save(settings);
        log.info("Company settings of tenant {} created ({}, {})", tenantId, settings.getTimezone(), settings.getCurrency());
    }

    public List<OfficeLocationResponse> listOffices(UUID tenantId) {
        return officeLocationRepository.findAllByTenantId(tenantId).stream()
                .map(OfficeLocationResponse::from)
                .toList();
    }

    @Transactional
    public OfficeLocationResponse addOffice(UUID tenantId, CreateOfficeLocationRequest request) {
        log.info("Adding office location '{}' for tenant {}", request.name(), tenantId);
        var office = OfficeLocation.builder()
                .tenantId(tenantId)
                .name(request.name())
                .address(request.address())
                .city(request.city())
                .phone(request.phone())
                .isHeadquarters(request.isHeadquarters())
                .build();
        var saved = officeLocationRepository.save(office);
        audit.record(tenantId, "OFFICE_ADDED", "Office '" + request.name() + "' added");
        return OfficeLocationResponse.from(saved);
    }

    @Transactional
    public void deleteOffice(UUID tenantId, UUID officeId) {
        log.info("Deleting office {} for tenant {}", officeId, tenantId);
        var office = officeLocationRepository.findByIdAndTenantId(officeId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Office location", officeId));
        officeLocationRepository.delete(office);
        audit.record(tenantId, "OFFICE_DELETED", "Office '" + office.getName() + "' deleted");
    }
}
