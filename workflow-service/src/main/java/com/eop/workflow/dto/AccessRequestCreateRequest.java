package com.eop.workflow.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AccessRequestCreateRequest {

    @NotBlank
    private String itemName;

}
