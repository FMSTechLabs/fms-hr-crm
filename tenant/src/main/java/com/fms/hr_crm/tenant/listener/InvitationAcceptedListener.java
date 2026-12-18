package com.fms.hr_crm.tenant.listener;

import com.fms.hr_crm.common.api.auth.InvitationAcceptedEvent;
import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.tenant.service.UserManagementService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Once auth has committed an accepted invitation, marks the user's profile in their tenant's schema ACTIVE.
 * A failure is logged and does not undo the acceptance: the person can sign in either way.
 */
@Component
@Slf4j
public class InvitationAcceptedListener {

    private final UserManagementService userManagementService;
    private final TransactionTemplate newTransaction;

    public InvitationAcceptedListener(UserManagementService userManagementService,
                                      PlatformTransactionManager transactions) {
        this.userManagementService = userManagementService;
        this.newTransaction = new TransactionTemplate(transactions);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onInvitationAccepted(InvitationAcceptedEvent event) {
        if (event.tenantId() == null) {
            return;
        }
        try {
            TenantContext.runAs(event.tenantId(), () -> newTransaction.executeWithoutResult(
                    status -> userManagementService.activateInvitedUser(event.tenantId(), event.userId())));
        } catch (RuntimeException e) {
            log.error("Could not activate the profile of {} in tenant {}: {}", event.email(), event.tenantId(),
                    e.getMessage());
        }
    }
}
