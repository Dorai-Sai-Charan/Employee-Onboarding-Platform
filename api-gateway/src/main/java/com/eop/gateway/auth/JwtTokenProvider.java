package com.eop.gateway.auth;

import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Validates JWTs minted by auth-service. The gateway never issues tokens, so this
 * only implements the parse/validate direction. Mirrors
 * server-java/src/main/java/com/eop/security/JwtService.java's parseClaims logic
 * exactly (same signing algorithm, same claim key names: "email", "role", "employeeId").
 */
@Component
public class JwtTokenProvider {

    private final SecretKey signingKey;

    public JwtTokenProvider(@Value("${jwt.secret}") String secret) {
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Parses and validates the given token, throwing {@link JwtException} (or one of its
     * subclasses - ExpiredJwtException, SignatureException, MalformedJwtException, etc.)
     * if the token is missing, malformed, expired, or has a bad signature.
     */
    public Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public AuthenticatedUser toAuthenticatedUser(Claims claims) {
        Long userId = Long.valueOf(claims.getSubject());
        String email = claims.get("email", String.class);
        String role = claims.get("role", String.class);
        Number employeeIdNumber = claims.get("employeeId", Number.class);
        Long employeeId = employeeIdNumber == null ? -1L : employeeIdNumber.longValue();
        return new AuthenticatedUser(userId, email, role, employeeId);
    }
}
