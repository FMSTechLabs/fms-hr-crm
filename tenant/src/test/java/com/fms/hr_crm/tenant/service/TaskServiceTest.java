package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.model.dto.request.CreateTaskRequest;
import com.fms.hr_crm.tenant.model.entity.Task;
import com.fms.hr_crm.tenant.repository.TaskRepository;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TaskServiceTest {

    private final TaskRepository taskRepository = mock(TaskRepository.class);
    private final TaskService taskService = new TaskService(taskRepository);

    @Test
    void taskWithoutAssigneeIsAssignedToItsCreator() {
        var creator = UUID.randomUUID();
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));
        var response = taskService.createTask(UUID.randomUUID(), creator,
                new CreateTaskRequest("Call back", null, null, null, null, null));
        assertThat(response.assignedToId()).isEqualTo(creator);
    }

    @Test
    void taskKeepsExplicitAssignee() {
        var assignee = UUID.randomUUID();
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));
        var response = taskService.createTask(UUID.randomUUID(), UUID.randomUUID(),
                new CreateTaskRequest("Call back", null, assignee, null, null, null));
        assertThat(response.assignedToId()).isEqualTo(assignee);
    }
}
