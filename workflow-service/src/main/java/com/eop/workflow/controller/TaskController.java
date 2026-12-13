package com.eop.workflow.controller;

import java.util.List;
import com.eop.workflow.dto.TaskCreateRequest;
import com.eop.workflow.dto.TaskResponse;
import com.eop.workflow.dto.TaskStatusUpdateRequest;
import com.eop.workflow.security.AuthenticatedUser;
import com.eop.workflow.service.TaskService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @PostMapping("/api/employees/{employeeId}/tasks")
    @PreAuthorize("hasRole('HR_ADMIN')")
    public ResponseEntity<TaskResponse> create(@PathVariable("employeeId") Long employeeId, @Valid @RequestBody TaskCreateRequest request,
                                                @AuthenticationPrincipal AuthenticatedUser actor) {
        return ResponseEntity.status(HttpStatus.CREATED).body(taskService.createTask(employeeId, request, actor));
    }

    @GetMapping("/api/employees/{employeeId}/tasks")
    public List<TaskResponse> listByEmployee(@PathVariable("employeeId") Long employeeId) {
        return taskService.listByEmployee(employeeId);
    }

    @PatchMapping("/api/tasks/{taskId}/status")
    public TaskResponse updateStatus(@PathVariable("taskId") Long taskId, @Valid @RequestBody TaskStatusUpdateRequest request,
                                      @AuthenticationPrincipal AuthenticatedUser actor) {
        return taskService.updateStatus(taskId, request, actor);
    }

}
