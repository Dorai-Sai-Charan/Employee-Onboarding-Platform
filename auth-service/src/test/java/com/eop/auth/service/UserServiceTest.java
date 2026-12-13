package com.eop.auth.service;

import java.util.List;

import com.eop.auth.dto.NewHireResult;
import com.eop.auth.dto.UserCreateRequest;
import com.eop.auth.dto.UserResponse;
import com.eop.auth.entity.Role;
import com.eop.auth.entity.User;
import com.eop.auth.kafka.AuthEventProducer;
import com.eop.auth.repository.UserRepository;
import com.eop.auth.security.AuthenticatedUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthEventProducer authEventProducer;

    @InjectMocks
    private UserService userService;

    private final AuthenticatedUser hrActor = new AuthenticatedUser(1L, "admin@eop.local", "HR_ADMIN", null);

    @Test
    void createUser_managerRole_savesWithGeneratedTempPassword() {
        UserCreateRequest request = new UserCreateRequest();
        request.setEmail("manager2@eop.local");
        request.setRole(Role.MANAGER);

        when(userRepository.existsByEmail("manager2@eop.local")).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setUserId(9L);
            return u;
        });

        UserResponse response = userService.createUser(request, hrActor);

        assertThat(response.getUserId()).isEqualTo(9L);
        assertThat(response.getRole()).isEqualTo(Role.MANAGER);
        assertThat(response.getTemporaryPassword()).isNotBlank();
    }

    @Test
    void createUser_emailAlreadyExists_throwsIllegalArgument() {
        UserCreateRequest request = new UserCreateRequest();
        request.setEmail("existing@eop.local");
        request.setRole(Role.IT);

        when(userRepository.existsByEmail("existing@eop.local")).thenReturn(true);

        assertThatThrownBy(() -> userService.createUser(request, hrActor))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void createUser_newHireRole_isRejected() {
        UserCreateRequest request = new UserCreateRequest();
        request.setEmail("someone@eop.local");
        request.setRole(Role.NEW_HIRE);

        when(userRepository.existsByEmail("someone@eop.local")).thenReturn(false);

        assertThatThrownBy(() -> userService.createUser(request, hrActor))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("employee creation flow");
    }

    @Test
    void findByRole_returnsOnlyMatchingUsers() {
        User manager = new User();
        manager.setRole(Role.MANAGER);
        User it = new User();
        it.setRole(Role.IT);
        when(userRepository.findAll()).thenReturn(List.of(manager, it));

        List<User> managers = userService.findByRole(Role.MANAGER);

        assertThat(managers).containsExactly(manager);
    }

    @Test
    void createNewHire_newEmail_createsNewHireUserWithMustChangePassword() {
        when(userRepository.existsByEmail("newhire2@eop.local")).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setUserId(10L);
            return u;
        });

        NewHireResult result = userService.createNewHire("newhire2@eop.local");

        assertThat(result.userId()).isEqualTo(10L);
        assertThat(result.tempPassword()).isNotBlank();
    }

    @Test
    void createNewHire_emailAlreadyExists_throwsIllegalArgument() {
        when(userRepository.existsByEmail("dup@eop.local")).thenReturn(true);

        assertThatThrownBy(() -> userService.createNewHire("dup@eop.local"))
                .isInstanceOf(IllegalArgumentException.class);
    }

}
