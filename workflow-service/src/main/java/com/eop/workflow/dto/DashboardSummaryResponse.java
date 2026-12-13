package com.eop.workflow.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@AllArgsConstructor
public class DashboardSummaryResponse {

    private String role;
    private List<EmployeeResponse> employees;
    private int pendingAccessCount;
    private int pendingApprovalCount;

}
