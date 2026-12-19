package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.dto.request.CreateTaskRequest;
import com.fms.hr_crm.tenant.model.dto.request.UpdateTaskRequest;
import com.fms.hr_crm.tenant.model.dto.response.TaskResponse;
import com.fms.hr_crm.tenant.model.entity.Task;
import com.fms.hr_crm.tenant.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TaskService {

    private final TaskRepository taskRepository;

    public List<TaskResponse> listTasks(UUID tenantId) {
        log.debug("Listing tasks for tenant {}", tenantId);
        return taskRepository.findAllByTenantId(tenantId).stream()
                .map(TaskResponse::from)
                .toList();
    }

    public List<TaskResponse> listMyTasks(UUID tenantId, UUID userId) {
        return taskRepository.findAllByTenantIdAndAssignedToId(tenantId, userId).stream()
                .map(TaskResponse::from)
                .toList();
    }

    public TaskResponse getTask(UUID tenantId, UUID taskId) {
        return TaskResponse.from(findOrThrow(tenantId, taskId));
    }

    /**
     * Creates a task. When no assignee is given the task is assigned to its creator,
     * so it shows up in the creator's own task list.
     */
    @Transactional
    public TaskResponse createTask(UUID tenantId, UUID creatorId, CreateTaskRequest request) {
        log.info("Creating task '{}' for tenant {}", request.title(), tenantId);
        var task = Task.builder()
                .tenantId(tenantId)
                .title(request.title())
                .description(request.description())
                .assignedToId(request.assignedToId() != null ? request.assignedToId() : creatorId)
                .dueDate(request.dueDate())
                .entityType(request.entityType())
                .entityId(request.entityId())
                .build();
        return TaskResponse.from(taskRepository.save(task));
    }

    @Transactional
    public TaskResponse updateTask(UUID tenantId, UUID taskId, UpdateTaskRequest request) {
        log.info("Updating task {} for tenant {}", taskId, tenantId);
        var task = findOrThrow(tenantId, taskId);
        if (request.title() != null) task.setTitle(request.title());
        if (request.description() != null) task.setDescription(request.description());
        if (request.status() != null) task.setStatus(request.status());
        if (request.assignedToId() != null) task.setAssignedToId(request.assignedToId());
        if (request.dueDate() != null && !request.dueDate().equals(task.getDueDate())) {
            task.setDueDate(request.dueDate());
            task.setReminderSentAt(null); // a new date gets its own reminder
        }
        return TaskResponse.from(taskRepository.save(task));
    }

    @Transactional
    public void deleteTask(UUID tenantId, UUID taskId) {
        log.info("Deleting task {} for tenant {}", taskId, tenantId);
        taskRepository.delete(findOrThrow(tenantId, taskId));
    }

    private Task findOrThrow(UUID tenantId, UUID taskId) {
        return taskRepository.findByIdAndTenantId(taskId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Task", taskId));
    }
}
