package com.eop.auth.security;

import com.eop.auth.entity.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService("unit-test-secret-key-at-least-32-characters-long", 3600000L);
    }

    @Test
    void generateToken_thenParseClaims_roundTripsAllFields() {
        String token = jwtService.generateToken(42L, "hr@eop.local", Role.HR_ADMIN, null);

        Claims claims = jwtService.parseClaims(token);

        assertThat(claims.getSubject()).isEqualTo("42");
        assertThat(claims.get("email", String.class)).isEqualTo("hr@eop.local");
        assertThat(claims.get("role", String.class)).isEqualTo("HR_ADMIN");
    }

    @Test
    void generateToken_forNewHire_carriesEmployeeId() {
        String token = jwtService.generateToken(4L, "newhire@eop.local", Role.NEW_HIRE, 1L);

        Claims claims = jwtService.parseClaims(token);

        assertThat(((Number) claims.get("employeeId")).longValue()).isEqualTo(1L);
    }

    @Test
    void parseClaims_tamperedToken_throwsJwtException() {
        String token = jwtService.generateToken(1L, "hr@eop.local", Role.HR_ADMIN, null);
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThatThrownBy(() -> jwtService.parseClaims(tampered)).isInstanceOf(JwtException.class);
    }

    @Test
    void parseClaims_signedWithDifferentSecret_throwsJwtException() {
        String token = jwtService.generateToken(1L, "hr@eop.local", Role.HR_ADMIN, null);
        JwtService otherService = new JwtService("a-completely-different-secret-key-32-chars-min", 3600000L);

        assertThatThrownBy(() -> otherService.parseClaims(token)).isInstanceOf(JwtException.class);
    }

}
