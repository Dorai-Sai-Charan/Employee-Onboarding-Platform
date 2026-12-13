package com.eop.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import com.eop.auth.dto.ChangePasswordRequest;
import com.eop.auth.dto.ForgotPasswordRequest;
import com.eop.auth.dto.LoginRequest;
import com.eop.auth.dto.LoginResponse;
import com.eop.auth.dto.RefreshResponse;
import com.eop.auth.dto.RegisterRequest;
import com.eop.auth.dto.ValidateResponse;
import com.eop.auth.entity.Role;
import com.eop.auth.entity.Session;
import com.eop.auth.entity.User;
import com.eop.auth.kafka.AuthEventProducer;
import com.eop.auth.repository.SessionRepository;
import com.eop.auth.repository.UserRepository;
import com.eop.auth.security.AuthenticatedUser;
import com.eop.auth.security.JwtService;
import com.eop.auth.util.TempPasswordGenerator;
import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final SessionRepository sessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthEventProducer authEventProducer;
    private final long refreshExpirationMs;

    public AuthService(UserRepository userRepository, SessionRepository sessionRepository,
                        PasswordEncoder passwordEncoder, JwtService jwtService,
                        AuthEventProducer authEventProducer,
                        @Value("${jwt.refresh-expiration-ms:604800000}") long refreshExpirationMs) {
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authEventProducer = authEventProducer;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    @Bulkhead(name = "api-calls")
    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail()).orElse(null);
        if (user == null) {
            // Anti-enumeration: an unknown email is only logged locally, never
            // published as an audit event - there's no valid actorUserId/actorRole
            // to satisfy the Mongo AuditLog schema's required fields (CONTRACTS.md §3.1).
            log.warn("Login attempt for unknown email: {}", request.getEmail());
            throw new BadCredentialsException("Invalid email or password");
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            authEventProducer.publishLoginFailed(user.getUserId(), user.getRole());
            throw new BadCredentialsException("Invalid email or password");
        }

        return toLoginResponse(user);
    }

    public LoginResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("A user with this email already exists");
        }
        if (request.getRole() == Role.NEW_HIRE) {
            throw new IllegalArgumentException("New hire accounts are created by HR, not self-registered");
        }

        User user = new User();
        user.setEmail(request.getEmail());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setRole(request.getRole());
        user.setMustChangePassword(false);
        user = userRepository.save(user);

        return toLoginResponse(user);
    }

    public void changePassword(AuthenticatedUser actor, ChangePasswordRequest request) {
        User user = userRepository.findById(actor.userId())
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw new BadCredentialsException("Current password is incorrect");
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        user.setMustChangePassword(false);
        userRepository.save(user);
    }

    public void forgotPassword(ForgotPasswordRequest request) {
        userRepository.findByEmail(request.getEmail()).ifPresent(user -> {
            String tempPassword = TempPasswordGenerator.generate();
            user.setPasswordHash(passwordEncoder.encode(tempPassword));
            user.setMustChangePassword(true);
            userRepository.save(user);

            // Post-split, employee-service (not auth-service) owns full-name data,
            // and no synchronous cross-service call is warranted just for a display
            // name in an email - fall back to the email address exactly as the
            // pre-split code already did when no Employee record existed.
            authEventProducer.publishPasswordReset(user.getEmail(), user.getEmail(), tempPassword);
        });
        // Always returns without indicating whether the email existed, so a caller
        // can't use this endpoint to enumerate registered accounts.
    }

    public RefreshResponse refresh(String refreshToken) {
        Session session = sessionRepository.findByRefreshTokenHash(hash(refreshToken))
                .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));

        if (session.isRevoked() || session.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BadCredentialsException("Refresh token expired or revoked");
        }

        User user = userRepository.findById(session.getUserId())
                .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));

        // Rotate on every refresh: revoke the presented session and issue a
        // brand-new one, rather than reusing/extending the same row - simpler
        // to reason about than sliding-expiration on a single session.
        session.setRevoked(true);
        sessionRepository.save(session);

        String newRefreshToken = createSession(user.getUserId());
        String newAccessToken = jwtService.generateToken(user.getUserId(), user.getEmail(), user.getRole(), null);
        return new RefreshResponse(newAccessToken, newRefreshToken);
    }

    @CircuitBreaker(name = "token-cache", fallbackMethod = "validateFallback")
    public Optional<ValidateResponse> validate(String token) {
        try {
            Claims claims = jwtService.parseClaims(token);
            Long userId = Long.valueOf(claims.getSubject());
            String role = claims.get("role", String.class);
            return Optional.of(new ValidateResponse(true, userId, role));
        } catch (JwtException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    // Resilience4j fallback for validate(String) - invoked by name via reflection
    // when the "token-cache" circuit is open; fails closed (treats as invalid).
    private Optional<ValidateResponse> validateFallback(String token, Throwable t) {
        log.warn("token-cache circuit open, failing validate() closed: {}", t.getMessage());
        return Optional.empty();
    }

    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        sessionRepository.findByRefreshTokenHash(hash(refreshToken)).ifPresent(session -> {
            session.setRevoked(true);
            sessionRepository.save(session);
        });
    }

    private LoginResponse toLoginResponse(User user) {
        // employeeId is always null here: post-split, auth-service owns only
        // `users`/`sessions` and has no table to resolve a linked Employee row
        // from (that's employee-service's data). Downstream services needing a
        // NEW_HIRE's own employee record should resolve it by userId (the
        // X-User-Id header), not by trusting an employeeId claim minted at
        // login time. AuthenticatedUser#hasEmployeeId() already treats a
        // missing/non-positive employeeId as the normal "no linked employee"
        // case, so this is a graceful degradation, not a broken contract.
        String token = jwtService.generateToken(user.getUserId(), user.getEmail(), user.getRole(), null);
        String refreshToken = createSession(user.getUserId());
        return new LoginResponse(token, user.getUserId(), user.getEmail(), user.getRole(), null,
                user.isMustChangePassword(), refreshToken);
    }

    private String createSession(Long userId) {
        String plainToken = UUID.randomUUID().toString() + UUID.randomUUID();
        Session session = new Session();
        session.setUserId(userId);
        session.setRefreshTokenHash(hash(plainToken));
        session.setIssuedAt(LocalDateTime.now());
        session.setExpiresAt(LocalDateTime.now().plus(refreshExpirationMs, ChronoUnit.MILLIS));
        session.setRevoked(false);
        sessionRepository.save(session);
        return plainToken;
    }

    private String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }

}
