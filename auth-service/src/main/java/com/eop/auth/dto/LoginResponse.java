package com.eop.auth.dto;

import com.eop.auth.entity.Role;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class LoginResponse {

    private String token;
    private Long userId;
    private String email;
    private Role role;
    private Long employeeId;
    private boolean mustChangePassword;
    // NEW (not in the pre-split monolith's LoginResponse): the plaintext
    // refresh token for the session just created (see AuthService#createSession).
    // Returned exactly once - only its SHA-256 hash is ever persisted. Purely
    // additive field; every field above is unchanged from today's shape.
    private String refreshToken;

}
