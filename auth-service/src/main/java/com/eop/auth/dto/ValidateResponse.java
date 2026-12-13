package com.eop.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ValidateResponse {

    private boolean valid;
    private Long userId;
    private String role;

}
