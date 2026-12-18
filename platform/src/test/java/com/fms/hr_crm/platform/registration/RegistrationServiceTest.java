package com.fms.hr_crm.platform.registration;

import com.fms.hr_crm.common.api.auth.UserAccountApi;
import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.model.dto.CreateTenantRequest;
import com.fms.hr_crm.platform.model.dto.ProvisioningStatusResponse;
import com.fms.hr_crm.platform.model.dto.RegistrationRequest;
import com.fms.hr_crm.platform.model.entity.ProvisioningRunStatus;
import com.fms.hr_crm.platform.model.entity.ProvisioningStep;
import com.fms.hr_crm.platform.model.entity.SignupSource;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantPlan;
import com.fms.hr_crm.platform.model.entity.TenantProvisioningRun;
import com.fms.hr_crm.platform.plan.PlanCatalogue;
import com.fms.hr_crm.platform.plan.PlanProperties;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.service.NewTenantDetails;
import com.fms.hr_crm.platform.service.TenantProvisioningService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RegistrationServiceTest {

    private static final String KEY = "0123456789abcdef-key";

    private final TenantProvisioningService provisioning = mock(TenantProvisioningService.class);
    private final TenantRepository tenants = mock(TenantRepository.class);
    private final UserAccountApi accounts = mock(UserAccountApi.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final PlanCatalogue plans = new PlanCatalogue(new PlanProperties(14, List.of(
            new PlanProperties.Plan(TenantPlan.STARTER, "Starter", "", BigDecimal.TEN, "INR", 3, 2, 100L, true, false, null),
            new PlanProperties.Plan(TenantPlan.ENTERPRISE, "Enterprise", "", null, "INR", null, null, null, false, false, null))));
    private final RegistrationService service = new RegistrationService(provisioning, tenants, plans, accounts, publisher);

    private final Tenant tenant = new Tenant();
    private final TenantProvisioningRun run = new TenantProvisioningRun();

    @BeforeEach
    void setUp() {
        tenant.setId(UUID.randomUUID());
        tenant.setName("Acme Homes");
        run.setTenantId(tenant.getId());
        run.setAdminEmail("olga@acme.local");
        run.setStatus(ProvisioningRunStatus.SUCCEEDED);
        when(tenants.findById(tenant.getId())).thenReturn(Optional.of(tenant));
        when(accounts.mayOwnNewTenant(any())).thenReturn(true);
    }

    private static RegistrationRequest request(TenantPlan plan, String website) {
        return new RegistrationRequest(KEY, " Acme Homes ", "Olga", "O", "olga@acme.local", "+91 98765 43210",
                "India", "Asia/Kolkata", "inr", plan, true, website);
    }

    private void provisioningSucceeds() {
        when(provisioning.register(any(), any())).thenReturn(tenant);
        when(provisioning.provision(tenant.getId())).thenReturn(status(null));
        when(provisioning.findByRegistrationKey(KEY)).thenReturn(Optional.empty(), Optional.of(run));
    }

    private ProvisioningStatusResponse status(String failedStep) {
        return new ProvisioningStatusResponse(tenant.getId(), failedStep == null ? "SUCCEEDED" : "FAILED", "TRIAL", 1,
                failedStep, null, "olga@acme.local", null, null, List.of());
    }

    @Test
    void registersASelfServiceTenantOnATrialAndProvisionsIt() {
        provisioningSucceeds();

        var response = service.register(request(TenantPlan.STARTER, null));

        assertThat(response.status()).isEqualTo("READY");
        assertThat(response.email()).isEqualTo("olga@acme.local");
        assertThat(response.trialDays()).isEqualTo(14);
        var create = ArgumentCaptor.forClass(CreateTenantRequest.class);
        var details = ArgumentCaptor.forClass(NewTenantDetails.class);
        verify(provisioning).register(create.capture(), details.capture());
        assertThat(create.getValue().name()).isEqualTo("Acme Homes");
        assertThat(details.getValue().createdBy()).isEqualTo(UserAccountApi.SELF_SIGN_UP);
        assertThat(details.getValue().timezone()).isEqualTo("Asia/Kolkata");
        assertThat(details.getValue().currency()).isEqualTo("INR");
        assertThat(details.getValue().registrationKey()).isEqualTo(KEY);

        var fresh = new Tenant();
        details.getValue().setup().accept(fresh);
        assertThat(fresh.getSignupSource()).isEqualTo(SignupSource.SELF_SIGN_UP);
        assertThat(fresh.getMaxRecruiters()).isEqualTo(3);
        assertThat(fresh.getSubscriptionExpiresAt()).isNotNull();
        assertThat(fresh.getTermsAcceptedAt()).isNotNull();
        assertThat(fresh.getCountry()).isEqualTo("India");
        verify(publisher).publishEvent(any(PlatformAuditEvent.class));
    }

    @Test
    void theSameFormSubmittedAgainReturnsTheSameRegistration() {
        when(provisioning.findByRegistrationKey(KEY)).thenReturn(Optional.of(run));

        assertThat(service.register(request(TenantPlan.STARTER, null)).status()).isEqualTo("READY");
        verify(provisioning, never()).register(any(), any());
    }

    @Test
    void aFailedSetUpIsReportedAsDelayedWithoutDetails() {
        when(provisioning.register(any(), any())).thenReturn(tenant);
        when(provisioning.provision(tenant.getId())).thenReturn(status(ProvisioningStep.CREATE_SCHEMA.name()));
        run.setStatus(ProvisioningRunStatus.FAILED);
        run.setLastError("SQLException: secret detail");
        when(provisioning.findByRegistrationKey(KEY)).thenReturn(Optional.empty(), Optional.of(run));

        var response = service.register(request(TenantPlan.STARTER, null));
        assertThat(response.status()).isEqualTo("DELAYED");
        assertThat(response.toString()).doesNotContain("secret");
    }

    @Test
    void botsFillingTheHoneypotCreateNothing() {
        var response = service.register(request(TenantPlan.STARTER, "http://spam.example"));
        assertThat(response.status()).isEqualTo("READY");
        verifyNoInteractions(provisioning);
    }

    @Test
    void plansSoldByUsCannotBeBoughtOnline() {
        when(provisioning.findByRegistrationKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.register(request(TenantPlan.ENTERPRISE, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("contact us");
    }

    @Test
    void refusesUnknownTimeZonesAndCurrencies() {
        when(provisioning.findByRegistrationKey(KEY)).thenReturn(Optional.empty());
        var badZone = new RegistrationRequest(KEY, "A", "O", "O", "o@a.local", "1234567", "India", "Mars/Base",
                "INR", TenantPlan.STARTER, true, null);
        assertThatThrownBy(() -> service.register(badZone)).hasMessageContaining("time zone");
        var badCurrency = new RegistrationRequest(KEY, "A", "O", "O", "o@a.local", "1234567", "India", "UTC",
                "XYZ", TenantPlan.STARTER, true, null);
        assertThatThrownBy(() -> service.register(badCurrency)).hasMessageContaining("currency");
    }

    @Test
    void refusesATakenNameOrAnAddressThatCannotOwnAnAgency() {
        when(provisioning.findByRegistrationKey(KEY)).thenReturn(Optional.empty());
        when(tenants.existsByName("Acme Homes")).thenReturn(true);
        assertThatThrownBy(() -> service.register(request(TenantPlan.STARTER, null)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("already registered");

        when(tenants.existsByName("Acme Homes")).thenReturn(false);
        when(accounts.mayOwnNewTenant("olga@acme.local")).thenReturn(false);
        assertThatThrownBy(() -> service.register(request(TenantPlan.STARTER, null)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("cannot register");
    }

    @Test
    void aSubmitRacingTheSameKeyReturnsTheWinner() {
        when(provisioning.findByRegistrationKey(KEY)).thenReturn(Optional.empty(), Optional.of(run));
        when(provisioning.register(any(), any())).thenThrow(new DataIntegrityViolationException("dup"));

        assertThat(service.register(request(TenantPlan.STARTER, null)).status()).isEqualTo("READY");
    }

    @Test
    void statusIsFoundByKeyOnly() {
        run.setStatus(ProvisioningRunStatus.IN_PROGRESS);
        when(provisioning.findByRegistrationKey(KEY)).thenReturn(Optional.of(run));
        assertThat(service.status(KEY).status()).isEqualTo("SETTING_UP");
        assertThatThrownBy(() -> service.status("other-key-123456")).isInstanceOf(IllegalArgumentException.class);
    }
}
