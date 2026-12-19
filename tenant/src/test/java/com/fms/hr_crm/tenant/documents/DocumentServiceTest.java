package com.fms.hr_crm.tenant.documents;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.account.TenantAuditRecorder;
import com.fms.hr_crm.tenant.billing.PlanGuard;
import com.fms.hr_crm.tenant.billing.PlanLimitException;
import com.fms.hr_crm.tenant.documents.storage.DocumentStorage;
import com.fms.hr_crm.tenant.documents.storage.StorageProperties;
import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.security.TenantAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.timeline.RecordType;
import com.fms.hr_crm.tenant.timeline.RecordVisibility;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.util.unit.DataSize;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class DocumentServiceTest {

    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final DocumentStorage storage = mock(DocumentStorage.class);
    private final RecordVisibility visibility = mock(RecordVisibility.class);
    private final PlanGuard planGuard = mock(PlanGuard.class);
    private final TenantAuditRecorder audit = mock(TenantAuditRecorder.class);
    private final StorageProperties props = new StorageProperties("local", DataSize.ofBytes(100), Duration.ofMinutes(5), null, null);
    private final DocumentService service = new DocumentService(documents, storage, props, visibility, planGuard, audit);
    private final UUID tenant = UUID.randomUUID();
    private final UUID record = UUID.randomUUID();
    private final byte[] pdf = "%PDF-1.4 test".getBytes(StandardCharsets.US_ASCII);

    private TenantUser user(Permission... permissions) {
        var set = EnumSet.noneOf(Permission.class);
        set.addAll(List.of(permissions));
        return new TenantUser(UUID.randomUUID(), "u@x.local", "SALES_AGENT", tenant, "TENANT",
                new TenantAccess(set, DataScope.ALL, null, null));
    }

    private Document stored(UUID uploader) {
        var d = Document.builder().id(UUID.randomUUID()).tenantId(tenant).entityType("CLIENT").entityId(record)
                .fileName("deed.pdf").contentType("application/pdf").sizeBytes(10).storageKey("k").uploadedBy(uploader).build();
        when(documents.findByIdAndTenantId(d.getId(), tenant)).thenReturn(Optional.of(d));
        return d;
    }

    @Test
    void uploadChecksTheRecordTypeSizeAndPlanThenStoresUnderTheTenant() {
        when(documents.save(any())).thenAnswer(i -> i.getArgument(0));
        var agent = user(Permission.CLIENTS_VIEW, Permission.CLIENTS_MANAGE);

        var view = service.upload(agent, "client", record, "C:\\docs\\Sale deed.pdf", pdf);

        assertThat(view.fileName()).isEqualTo("Sale deed.pdf");
        assertThat(view.contentType()).isEqualTo("application/pdf");
        assertThat(view.sizeBytes()).isEqualTo(pdf.length);
        verify(visibility).require(agent, RecordType.CLIENT, record);
        verify(planGuard).assertCanStore(tenant, pdf.length);
        verify(storage).put(org.mockito.ArgumentMatchers.startsWith(tenant + "/client/" + record + "/"), eq(pdf), eq("application/pdf"));
        verify(audit).record(eq(tenant), eq("DOCUMENT_UPLOADED"), anyString());
    }

    @Test
    void badUploadsAreRefusedBeforeAnythingIsStored() {
        var agent = user(Permission.CLIENTS_VIEW, Permission.CLIENTS_MANAGE);
        assertThatThrownBy(() -> service.upload(user(Permission.CLIENTS_VIEW), "CLIENT", record, "a.pdf", pdf))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.upload(agent, "CLIENT", record, "a.pdf", new byte[0])).hasMessageContaining("empty");
        assertThatThrownBy(() -> service.upload(agent, "CLIENT", record, "a.pdf", new byte[101])).hasMessageContaining("at most");
        assertThatThrownBy(() -> service.upload(agent, "CLIENT", record, "a.exe", pdf)).hasMessageContaining("Only");
        doThrow(new PlanLimitException("full")).when(planGuard).assertCanStore(tenant, pdf.length);
        assertThatThrownBy(() -> service.upload(agent, "CLIENT", record, "a.pdf", pdf)).isInstanceOf(PlanLimitException.class);
        verifyNoInteractions(storage);
    }

    @Test
    void readingNeedsAVisibleRecord() {
        var doc = stored(UUID.randomUUID());
        var viewer = user(Permission.CLIENTS_VIEW);
        when(storage.signedUrl("k", Duration.ofMinutes(5))).thenReturn(Optional.of("https://signed"));
        when(storage.get("k")).thenReturn(new byte[] {1});
        when(documents.findAllByTenantIdAndEntityTypeAndEntityIdOrderByCreatedAtDesc(tenant, "CLIENT", record)).thenReturn(List.of(doc));

        assertThat(service.list(viewer, "CLIENT", record)).hasSize(1);
        assertThat(service.link(viewer, doc.getId())).contains("https://signed");
        assertThat(service.content(viewer, doc.getId()).content()).containsExactly(1);
        assertThatThrownBy(() -> service.content(viewer, UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);
        verify(visibility, atLeast(3)).require(viewer, RecordType.CLIENT, record);
    }

    @Test
    void onlyTheUploaderOrSomeoneWhoMayDeleteLeadsRemovesAFile() {
        var uploader = user(Permission.CLIENTS_MANAGE);
        var colleague = user(Permission.CLIENTS_MANAGE);
        var manager = user(Permission.CLIENTS_MANAGE, Permission.LEADS_DELETE);
        var doc = stored(uploader.getUserId());

        assertThatThrownBy(() -> service.delete(colleague, doc.getId())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.delete(user(Permission.LEADS_DELETE), doc.getId())).isInstanceOf(AccessDeniedException.class);
        service.delete(manager, doc.getId());
        service.delete(uploader, doc.getId());
        verify(documents, times(2)).delete(doc);
        verify(storage, times(2)).delete("k"); // no transaction here, so straight away
    }
}
