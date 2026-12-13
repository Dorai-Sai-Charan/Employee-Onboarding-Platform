package com.eop.employee.dto;

import com.eop.employee.entity.EmployeeStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class EmployeeStatusUpdateRequest {

    @NotNull
    private EmployeeStatus status;

}
