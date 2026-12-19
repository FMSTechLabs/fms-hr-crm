package com.fms.hr_crm.tenant.repository;

import com.fms.hr_crm.tenant.model.entity.Task;
import com.fms.hr_crm.tenant.model.enums.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TaskRepository extends JpaRepository<Task, UUID> {
    List<Task> findAllByTenantId(UUID tenantId);
    Optional<Task> findByIdAndTenantId(UUID id, UUID tenantId);
    List<Task> findAllByTenantIdAndAssignedToId(UUID tenantId, UUID assignedToId);
    List<Task> findAllByTenantIdAndStatus(UUID tenantId, TaskStatus status);
    List<Task> findAllByTenantIdAndEntityTypeAndEntityId(UUID tenantId, String entityType, UUID entityId);
    List<Task> findAllByTenantIdAndStatusInAndDueDateLessThanEqualAndReminderSentAtIsNull(
            UUID tenantId, java.util.Collection<TaskStatus> statuses, java.time.LocalDate dueOnOrBefore);
}
