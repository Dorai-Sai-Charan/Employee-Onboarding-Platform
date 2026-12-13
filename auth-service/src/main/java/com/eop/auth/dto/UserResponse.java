package com.eop.auth.dto;

import com.eop.auth.entity.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@AllArgsConstructor
public class UserResponse {

    private Long userId;
    private String email;
    private Role role;
    private String temporaryPassword;

}
