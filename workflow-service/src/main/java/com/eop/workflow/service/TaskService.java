package com.eop.workflow.service;

import java.util.List;
import java.util.Map;
import com.eop.workflow.dto.TaskCreateRequest;
import com.eop.workflow.dto.TaskResponse;
import com.eop.workflow.dto.TaskStatusUpdateRequest;
import com.eop.workflow.entity.OnboardingTask;
import com.eop.workflow.entity.Role;
import com.eop.workflow.entity.TaskStatus;
import com.eop.workflow.exception.AccessDeniedBusinessException;
import com.eop.workflow.exception.ResourceNotFoundException;
import com.eop.workflow.feign.EmployeeServiceClient;
import com.eop.workflow.kafka.WorkflowEventProducer;
import com.eop.workflow.repository.OnboardingTaskRepository;
import com.eop.workflow.security.AuthenticatedUser;
import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaskService {

    private final OnboardingTaskRepository taskRepository;
    private final EmployeeServiceClient employeeServiceClient;
    private final WorkflowEventProducer eventProducer;
    private final CompletionPercentageService completionPercentageService;

    public TaskService(OnboardingTaskRepository taskRepository, EmployeeServiceClient employeeServiceClient,
                        WorkflowEventProducer eventProducer, CompletionPercentageService completionPercentageService) {
        this.taskRepository = taskRepository;
        this.employeeServiceClient = employeeServiceClient;
        this.eventProducer = eventProducer;
        this.completionPercentageService = completionPercentageService;
    }

    @Bulkhead(name = "task-operations")
    @Transactional
    public TaskResponse createTask(Long employeeId, TaskCreateRequest request, AuthenticatedUser actor) {
        // throws ResourceNotFoundException (via EmployeeServiceClientFallback) if the
        // employee doesn't exist or employee-service is unreachable - fail fast on writes.
        employeeServiceClient.getEmployeeById(employeeId);

        OnboardingTask task = new OnboardingTask();
        task.setEmployeeId(employeeId);
        task.setTaskName(request.getTaskName());
        task.setOwnerRole(request.getOwnerRole());
        task.setDueDate(request.getDueDate());
        task.setStatus(TaskStatus.PENDING);
        task = taskRepository.save(task);

        eventProducer.recordAuditLog(actor.userId(), Role.valueOf(actor.role()), "TASK_CREATED",
                employeeId, Map.of("taskName", task.getTaskName(), "ownerRole", task.getOwnerRole().name()));

        return toResponse(task);
    }

    public List<TaskResponse> listByEmployee(Long employeeId) {
        return taskRepository.findByEmployeeId(employeeId).stream().map(this::toResponse).toList();
    }

    @Bulkhead(name = "task-operations")
    @Transactional
    public TaskResponse updateStatus(Long taskId, TaskStatusUpdateRequest request, AuthenticatedUser actor) {
        OnboardingTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found: " + taskId));

        Role actorRole = Role.valueOf(actor.role());
        boolean isOwner = task.getOwnerRole() == actorRole
                && (actorRole != Role.NEW_HIRE || task.getEmployeeId().equals(actor.employeeId()));
        boolean isHrAdmin = actorRole == Role.HR_ADMIN;

        if (!isOwner && !isHrAdmin) {
            throw new AccessDeniedBusinessException("Only the owning role (or HR/Admin) can update this task");
        }

        task.setStatus(request.getStatus());
        if (request.getStatus() == TaskStatus.COMPLETED) {
            task.markCompleted();
        }
        task = taskRepository.save(task);

        completionPercentageService.recomputeAndPublish(task.getEmployeeId());

        eventProducer.recordAuditLog(actor.userId(), actorRole, "TASK_STATUS_CHANGED",
                task.getEmployeeId(), Map.of("taskName", task.getTaskName(), "newStatus", task.getStatus().name()));

        return toResponse(task);
    }

    private TaskResponse toResponse(OnboardingTask task) {
        return TaskResponse.builder()
                .taskId(task.getTaskId())
                .employeeId(task.getEmployeeId())
                .taskName(task.getTaskName())
                .ownerRole(task.getOwnerRole())
                .status(task.getStatus())
                .dueDate(task.getDueDate())
                .completedDate(task.getCompletedDate())
                .build();
    }

}
