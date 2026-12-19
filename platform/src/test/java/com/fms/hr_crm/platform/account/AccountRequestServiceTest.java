package com.fms.hr_crm.platform.account;

import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.repository.TenantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AccountRequestServiceTest {

    private final AccountRequestRepository repository = mock(AccountRequestRepository.class);
    private final TenantRepository tenants = mock(TenantRepository.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final AccountRequestService service = new AccountRequestService(repository, tenants, publisher);
    private final UUID tenant = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(repository.save(any(AccountRequest.class))).thenAnswer(inv -> {
            AccountRequest r = inv.getArgument(0);
            if (r.getId() == null) r.setId(UUID.randomUUID());
            return r;
        });
        var t = new Tenant();
        t.setName("Acme");
        when(tenants.findById(tenant)).thenReturn(Optional.of(t));
    }

    private AccountRequest stored(AccountRequestType type, AccountRequestStatus status) {
        var r = new AccountRequest();
        r.setId(UUID.randomUUID());
        r.setTenantId(tenant);
        r.setType(type);
        r.setStatus(status);
        r.setSubject("Help");
        r.setRequestedBy("o@acme.local");
        when(repository.findById(r.getId())).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    void aSupportRequestNeedsASubjectAndIsAudited() {
        var view = service.create(tenant, "o@acme.local", "support", "Cannot import leads", "  details  ");
        assertThat(view.type()).isEqualTo("SUPPORT");
        assertThat(view.status()).isEqualTo("OPEN");
        assertThat(view.message()).isEqualTo("details");
        verify(publisher).publishEvent(any(PlatformAuditEvent.class));

        assertThatThrownBy(() -> service.create(tenant, "o@acme.local", "SUPPORT", " ", null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void exportAndCancellationGetASubjectAndOnlyOneMayBeOpen() {
        assertThat(service.create(tenant, "o@acme.local", "DATA_EXPORT", null, null).subject())
                .isEqualTo("Export of our data");
        when(repository.existsByTenantIdAndTypeAndStatusIn(eq(tenant), eq(AccountRequestType.CANCELLATION), anyCollection()))
                .thenReturn(true);
        assertThatThrownBy(() -> service.create(tenant, "o@acme.local", "CANCELLATION", null, null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.create(tenant, "o@acme.local", "REFUND", "x", null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aCustomerWithdrawsOnlyTheirOwnOpenRequests() {
        var open = stored(AccountRequestType.SUPPORT, AccountRequestStatus.OPEN);
        assertThat(service.withdraw(tenant, open.getId(), "o@acme.local").status()).isEqualTo("WITHDRAWN");
        assertThat(open.getResolvedAt()).isNotNull();

        assertThatThrownBy(() -> service.withdraw(UUID.randomUUID(), open.getId(), "x"))
                .isInstanceOf(IllegalArgumentException.class);
        var closed = stored(AccountRequestType.SUPPORT, AccountRequestStatus.RESOLVED);
        assertThatThrownBy(() -> service.withdraw(tenant, closed.getId(), "x")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void platformStaffMoveRequestsOnWithANote() {
        var open = stored(AccountRequestType.DATA_EXPORT, AccountRequestStatus.OPEN);
        var progress = service.handle(open.getId(), "in_progress", "Preparing it", "staff@x.local");
        assertThat(progress.status()).isEqualTo("IN_PROGRESS");
        assertThat(progress.tenantName()).isEqualTo("Acme");
        var done = service.handle(open.getId(), "RESOLVED", null, "staff@x.local");
        assertThat(done.resolutionNote()).isEqualTo("Preparing it");
        assertThat(open.getResolvedAt()).isNotNull();
        assertThat(open.getHandledBy()).isEqualTo("staff@x.local");

        assertThatThrownBy(() -> service.handle(open.getId(), "IN_PROGRESS", null, "s"))
                .isInstanceOf(IllegalStateException.class);
        var another = stored(AccountRequestType.SUPPORT, AccountRequestStatus.OPEN);
        assertThatThrownBy(() -> service.handle(another.getId(), "WITHDRAWN", null, "s"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.handle(another.getId(), "nonsense", null, "s"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.handle(UUID.randomUUID(), "RESOLVED", null, "s"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void listsForTheTenantAndForThePlatform() {
        var r = stored(AccountRequestType.SUPPORT, AccountRequestStatus.OPEN);
        when(repository.findAllByTenantIdOrderByCreatedAtDesc(tenant)).thenReturn(List.of(r));
        when(repository.findAllByStatusIn(anyCollection(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(r)));

        assertThat(service.forTenant(tenant)).hasSize(1);
        assertThat(service.forPlatform(true, 0, 500).getContent()).extracting(x -> x.tenantName()).containsExactly("Acme");
        assertThat(service.forPlatform(false, 0, 10).getContent()).hasSize(1);
    }
}
