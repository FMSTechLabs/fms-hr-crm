package com.fms.hr_crm.tenant.documents;

import java.time.LocalDateTime;
import java.util.UUID;

public record DocumentView(UUID id, String entityType, UUID entityId, String fileName, String contentType,
                           long sizeBytes, UUID uploadedBy, LocalDateTime createdAt) {

    static DocumentView from(Document d) {
        return new DocumentView(d.getId(), d.getEntityType(), d.getEntityId(), d.getFileName(), d.getContentType(),
                d.getSizeBytes(), d.getUploadedBy(), d.getCreatedAt());
    }
}
