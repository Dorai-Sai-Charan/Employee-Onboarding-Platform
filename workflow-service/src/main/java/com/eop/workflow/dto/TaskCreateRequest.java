package com.eop.workflow.dto;

import java.time.LocalDate;
import com.eop.workflow.entity.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class TaskCreateRequest {

    @NotBlank
    private String taskName;

    @NotNull
    private Role ownerRole;

    private LocalDate dueDate;

}
