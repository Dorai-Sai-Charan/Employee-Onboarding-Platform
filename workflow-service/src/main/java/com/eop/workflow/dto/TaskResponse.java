package com.eop.workflow.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import com.eop.workflow.entity.Role;
import com.eop.workflow.entity.TaskStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@AllArgsConstructor
public class TaskResponse {

    private Long taskId;
    private Long employeeId;
    private String taskName;
    private Role ownerRole;
    private TaskStatus status;
    private LocalDate dueDate;
    private LocalDateTime completedDate;

}
