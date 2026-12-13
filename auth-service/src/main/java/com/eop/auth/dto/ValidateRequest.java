package com.eop.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ValidateRequest {

    @NotBlank
    private String token;

}
