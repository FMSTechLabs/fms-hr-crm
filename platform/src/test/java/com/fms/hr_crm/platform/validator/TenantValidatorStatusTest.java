package com.fms.hr_crm.platform.validator;

import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.repository.TenantRepository;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class TenantValidatorStatusTest {

    private final TenantValidator validator = new TenantValidator(mock(TenantRepository.class));

    @Test
    void aTenantBeingProvisionedCannotChangeStatus() {
        assertThatThrownBy(() -> validator.validateStatusTransition(TenantStatus.PROVISIONING, TenantStatus.ACTIVE))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aFailedProvisioningCanOnlyBeDeactivated() {
        assertThatThrownBy(() -> validator.validateStatusTransition(TenantStatus.PROVISIONING_FAILED, TenantStatus.ACTIVE))
                .isInstanceOf(IllegalStateException.class);
        assertThatCode(() -> validator.validateStatusTransition(TenantStatus.PROVISIONING_FAILED, TenantStatus.INACTIVE))
                .doesNotThrowAnyException();
    }

    @Test
    void provisioningStatesCannotBeSetByHand() {
        assertThatThrownBy(() -> validator.validateStatusTransition(TenantStatus.ACTIVE, TenantStatus.PROVISIONING))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void ordinaryTransitionsStillWork() {
        assertThatCode(() -> validator.validateStatusTransition(TenantStatus.TRIAL, TenantStatus.ACTIVE))
                .doesNotThrowAnyException();
    }
}
