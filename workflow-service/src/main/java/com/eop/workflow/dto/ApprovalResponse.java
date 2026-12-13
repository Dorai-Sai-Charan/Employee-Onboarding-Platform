package com.eop.workflow.dto;

import java.time.LocalDateTime;
import com.eop.workflow.entity.ApprovalStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@AllArgsConstructor
public class ApprovalResponse {

    private Long approvalId;
    private Long employeeId;
    private String employeeName;
    private Long managerUserId;
    private String title;
    private ApprovalStatus status;
    private String comment;
    private LocalDateTime decidedDate;

}
