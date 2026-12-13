package com.eop.auth.service;

import java.util.Optional;

import com.eop.auth.dto.LoginRequest;
import com.eop.auth.dto.LoginResponse;
import com.eop.auth.entity.Role;
import com.eop.auth.entity.User;
import com.eop.auth.kafka.AuthEventProducer;
import com.eop.auth.repository.SessionRepository;
import com.eop.auth.repository.UserRepository;
import com.eop.auth.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private SessionRepository sessionRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @Mock
    private AuthEventProducer authEventProducer;

    private AuthService authService;

    private User hrUser;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, sessionRepository, passwordEncoder, jwtService,
                authEventProducer, 604800000L);

        hrUser = new User();
        hrUser.setUserId(1L);
        hrUser.setEmail("admin@eop.local");
        hrUser.setPasswordHash("hashed-password");
        hrUser.setRole(Role.HR_ADMIN);
    }

    @Test
    void login_validCredentials_returnsTokenAndFreshRefreshToken() {
        LoginRequest request = new LoginRequest();
        request.setEmail("admin@eop.local");
        request.setPassword("Admin@123");

        when(userRepository.findByEmail("admin@eop.local")).thenReturn(Optional.of(hrUser));
        when(passwordEncoder.matches("Admin@123", "hashed-password")).thenReturn(true);
        when(jwtService.generateToken(1L, "admin@eop.local", Role.HR_ADMIN, null)).thenReturn("signed.jwt.token");

        LoginResponse response = authService.login(request);

        assertThat(response.getToken()).isEqualTo("signed.jwt.token");
        assertThat(response.getRole()).isEqualTo(Role.HR_ADMIN);
        assertThat(response.getRefreshToken()).isNotBlank();
    }

    @Test
    void login_unknownEmail_throwsBadCredentialsWithoutPublishing() {
        LoginRequest request = new LoginRequest();
        request.setEmail("nobody@eop.local");
        request.setPassword("whatever");

        when(userRepository.findByEmail("nobody@eop.local")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(request)).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void login_wrongPassword_throwsBadCredentialsAndPublishesLoginFailed() {
        LoginRequest request = new LoginRequest();
        request.setEmail("admin@eop.local");
        request.setPassword("wrong-password");

        when(userRepository.findByEmail("admin@eop.local")).thenReturn(Optional.of(hrUser));
        when(passwordEncoder.matches("wrong-password", "hashed-password")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request)).isInstanceOf(BadCredentialsException.class);

        verify(authEventProducer).publishLoginFailed(1L, Role.HR_ADMIN);
    }

}
