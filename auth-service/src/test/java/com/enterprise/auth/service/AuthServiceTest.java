package com.enterprise.auth.service;

import com.enterprise.auth.dto.AuthResponse;
import com.enterprise.auth.dto.LoginRequest;
import com.enterprise.auth.dto.RegisterRequest;
import com.enterprise.auth.dto.UpdateUserRequest;
import com.enterprise.auth.dto.UserResponse;
import com.enterprise.auth.entity.Role;
import com.enterprise.auth.entity.User;
import com.enterprise.auth.exception.DuplicateResourceException;
import com.enterprise.auth.exception.ResourceNotFoundException;
import com.enterprise.auth.exception.UnauthorizedException;
import com.enterprise.auth.repository.UserRepository;
import com.enterprise.auth.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @InjectMocks
    private AuthService authService;

    private User sampleUser;

    @BeforeEach
    void setUp() {
        sampleUser = new User("Alice", "alice@company.com", "$2a$10$hashed", Role.RECRUITER, "Talent");
        sampleUser.setId(1L);
    }

    @Test
    void registerSuccessHashesPasswordAndMintsToken() {
        when(userRepository.existsByEmail("alice@company.com")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$10$hashed");
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);
        when(jwtTokenProvider.generateToken(sampleUser)).thenReturn("jwt-token");

        AuthResponse response = authService.register(
                new RegisterRequest("Alice", "alice@company.com", "secret123", Role.RECRUITER, "Talent"));

        assertThat(response.getToken()).isEqualTo("jwt-token");
        assertThat(response.getUser().getEmail()).isEqualTo("alice@company.com");
        verify(passwordEncoder).encode("secret123");
    }

    @Test
    void registerDuplicateEmailThrowsConflict() {
        when(userRepository.existsByEmail("alice@company.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("Alice", "alice@company.com", "secret123", Role.RECRUITER, "Talent")))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void loginWithInvalidPasswordThrowsUnauthorized() {
        when(userRepository.findByEmail("alice@company.com")).thenReturn(Optional.of(sampleUser));
        when(passwordEncoder.matches("wrong", "$2a$10$hashed")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("alice@company.com", "wrong")))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void updateAndDeleteUserWorkAndValidateMissingId() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser));
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);

        UserResponse updated = authService.updateUser(1L, new UpdateUserRequest("Alice Updated", Role.HR_MANAGER, "HR", null));
        assertThat(updated.getName()).isEqualTo("Alice Updated");
        assertThat(updated.getRole()).isEqualTo(Role.HR_MANAGER);

        authService.deleteUser(1L);
        verify(userRepository).delete(sampleUser);

        when(userRepository.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.getUserById(999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
