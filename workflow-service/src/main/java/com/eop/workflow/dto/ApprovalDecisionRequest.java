package com.eop.workflow.dto;

import com.eop.workflow.entity.ApprovalStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ApprovalDecisionRequest {

    @NotNull
    private ApprovalStatus status;

    private String comment;

}
