package com.fms.hr_crm.tenant.repository;

import com.fms.hr_crm.tenant.model.entity.Note;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NoteRepository extends JpaRepository<Note, UUID> {
    List<Note> findAllByTenantIdAndEntityTypeAndEntityId(UUID tenantId, String entityType, UUID entityId);
    Optional<Note> findByIdAndTenantId(UUID id, UUID tenantId);
}
