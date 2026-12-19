package com.fms.hr_crm.tenant.documents;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.account.TenantAuditRecorder;
import com.fms.hr_crm.tenant.billing.PlanGuard;
import com.fms.hr_crm.tenant.documents.storage.DocumentStorage;
import com.fms.hr_crm.tenant.documents.storage.StorageProperties;
import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.timeline.RecordType;
import com.fms.hr_crm.tenant.timeline.RecordVisibility;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Files on leads, clients and properties. People see, upload and remove files only on records they may see; uploads
 * need the right to change that kind of record, are checked by type and size, and count toward the plan's storage.
 * Keys start with the tenant id: {@code <tenant>/<type>/<record>/<document>-<name>}.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DocumentService {

    private final DocumentRepository documents;
    private final DocumentStorage storage;
    private final StorageProperties properties;
    private final RecordVisibility visibility;
    private final PlanGuard planGuard;
    private final TenantAuditRecorder audit;

    public record Download(String fileName, String contentType, byte[] content) {
    }

    @Transactional(readOnly = true)
    public List<DocumentView> list(TenantUser user, String entityType, UUID entityId) {
        var type = RecordType.parse(entityType);
        visibility.require(user, type, entityId);
        return documents.findAllByTenantIdAndEntityTypeAndEntityIdOrderByCreatedAtDesc(user.getTenantId(), type.name(), entityId)
                .stream().map(DocumentView::from).toList();
    }

    @Transactional
    public DocumentView upload(TenantUser user, String entityType, UUID entityId, String originalName, byte[] content) {
        var type = RecordType.parse(entityType);
        visibility.require(user, type, entityId);
        requireChange(user, type);
        if (content == null || content.length == 0) {
            throw new IllegalArgumentException("The file is empty");
        }
        if (content.length > properties.maxFileSize().toBytes()) {
            throw new IllegalArgumentException("A file can be at most " + properties.maxFileSize().toMegabytes() + " MB");
        }
        var name = FileTypes.cleanName(originalName);
        var contentType = FileTypes.detect(name, content)
                .orElseThrow(() -> new IllegalArgumentException("Only " + FileTypes.ALLOWED + " files can be attached"));
        planGuard.assertCanStore(user.getTenantId(), content.length);

        var id = UUID.randomUUID();
        var key = user.getTenantId() + "/" + type.name().toLowerCase() + "/" + entityId + "/" + id + "-" + FileTypes.keyName(name);
        storage.put(key, content, contentType);
        afterRollback(() -> storage.delete(key)); // no orphan file if saving the row fails

        var saved = documents.save(Document.builder().tenantId(user.getTenantId()).entityType(type.name())
                .entityId(entityId).fileName(name).contentType(contentType).sizeBytes(content.length)
                .storageKey(key).uploadedBy(user.getUserId()).build());
        audit.record(user.getTenantId(), "DOCUMENT_UPLOADED", name + " added to " + type.name().toLowerCase());
        log.info("Document {} ({} bytes, {}) added to {} {} in tenant {} via {}", saved.getId(), content.length,
                contentType, type, entityId, user.getTenantId(), storage.name());
        return DocumentView.from(saved);
    }

    /** A short-lived link to the file when the storage offers one; empty means download it through {@link #content}. */
    @Transactional(readOnly = true)
    public Optional<String> link(TenantUser user, UUID documentId) {
        var document = visible(user, documentId);
        return storage.signedUrl(document.getStorageKey(), properties.linkTtl());
    }

    @Transactional(readOnly = true)
    public Download content(TenantUser user, UUID documentId) {
        var document = visible(user, documentId);
        return new Download(document.getFileName(), document.getContentType(), storage.get(document.getStorageKey()));
    }

    @Transactional
    public void delete(TenantUser user, UUID documentId) {
        var document = visible(user, documentId);
        requireChange(user, RecordType.parse(document.getEntityType()));
        if (!document.getUploadedBy().equals(user.getUserId()) && !user.can(Permission.LEADS_DELETE)) {
            throw new AccessDeniedException("Only the person who added this file can delete it");
        }
        documents.delete(document);
        var key = document.getStorageKey();
        afterCommit(() -> {
            try {
                storage.delete(key);
            } catch (RuntimeException e) {
                log.warn("Stored file {} could not be removed: {}", key, e.getMessage());
            }
        });
        audit.record(user.getTenantId(), "DOCUMENT_DELETED", document.getFileName() + " removed");
        log.info("Document {} deleted in tenant {}", documentId, user.getTenantId());
    }

    private Document visible(TenantUser user, UUID documentId) {
        var document = documents.findByIdAndTenantId(documentId, user.getTenantId())
                .orElseThrow(() -> new ResourceNotFoundException("Document", documentId));
        visibility.require(user, RecordType.parse(document.getEntityType()), document.getEntityId());
        return document;
    }

    private static void requireChange(TenantUser user, RecordType type) {
        if (!user.can(type.change())) {
            throw new AccessDeniedException("Needs " + type.change());
        }
    }

    private static void afterRollback(Runnable work) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        work.run();
                    }
                }
            });
        }
    }

    private static void afterCommit(Runnable work) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    work.run();
                }
            });
        } else {
            work.run();
        }
    }
}
