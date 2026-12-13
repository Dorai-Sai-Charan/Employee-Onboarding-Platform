package com.eop.workflow.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ApprovalCreateRequest {

    @NotBlank
    private String title;

}
