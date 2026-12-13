package com.eop.employee.dto;

import com.eop.employee.entity.EmployeeStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

/** Identical field set to today's monolith EmployeeResponse - also reused verbatim as the
 *  /internal/employees/{id} shape consumed by workflow-service (CONTRACTS.md §4.2). */
@Data
@Builder
@AllArgsConstructor
public class EmployeeResponse {

    private Long employeeId;
    private String fullName;
    private String email;
    private String department;
    private Long managerUserId;
    private String managerName;
    private EmployeeStatus status;
    private int profileCompletionPct;
    private int taskCompletionPct;
    private int approvalCompletionPct;
    private int accessCompletionPct;

}
