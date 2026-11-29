package com.enterprise.auth.service;

import com.enterprise.auth.dto.AuthResponse;
import com.enterprise.auth.dto.LoginRequest;
import com.enterprise.auth.dto.RegisterRequest;
import com.enterprise.auth.dto.UpdateUserRequest;
import com.enterprise.auth.dto.UserResponse;
import com.enterprise.auth.entity.Role;
import com.enterprise.auth.entity.User;
import com.enterprise.auth.exception.BadRequestException;
import com.enterprise.auth.exception.DuplicateResourceException;
import com.enterprise.auth.exception.ForbiddenException;
import com.enterprise.auth.exception.ResourceNotFoundException;
import com.enterprise.auth.exception.UnauthorizedException;
import com.enterprise.auth.repository.UserRepository;
import com.enterprise.auth.security.JwtTokenProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class AuthService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new DuplicateResourceException("Email address already registered: " + request.getEmail());
        }

        Role userRole = request.getRole() != null ? request.getRole() : Role.RECRUITER;
        String encodedPassword = passwordEncoder.encode(request.getPassword());

        User user = new User(
                request.getName(),
                request.getEmail(),
                encodedPassword,
                userRole,
                request.getDepartment() != null ? request.getDepartment() : "Talent Acquisition"
        );

        User savedUser = userRepository.save(user);
        String token = jwtTokenProvider.generateToken(savedUser);

        return new AuthResponse(token, new UserResponse(savedUser));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials: User not found"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new UnauthorizedException("Invalid credentials: Incorrect password");
        }

        if (!user.isActive()) {
            throw new ForbiddenException("Account is deactivated. Please contact an administrator.");
        }

        String token = jwtTokenProvider.generateToken(user);
        return new AuthResponse(token, new UserResponse(user));
    }

    public boolean validateToken(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        return jwtTokenProvider.validateToken(token);
    }

    @Transactional(readOnly = true)
    public UserResponse getUserByEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new BadRequestException("Email cannot be empty");
        }
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
        return new UserResponse(user);
    }

    @Transactional(readOnly = true)
    public List<UserResponse> getAllUsers() {
        return userRepository.findAll().stream()
                .map(UserResponse::new)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<UserResponse> getActiveUsersByRole(Role role) {
        return userRepository.findByRole(role).stream()
                .filter(User::isActive)
                .map(UserResponse::new)
                .collect(Collectors.toList());
    }

    @Transactional
    public UserResponse createUserByAdmin(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new DuplicateResourceException("Email address already registered: " + request.getEmail());
        }
        Role userRole = request.getRole() != null ? request.getRole() : Role.CANDIDATE;
        User user = new User(
                request.getName(),
                request.getEmail(),
                passwordEncoder.encode(request.getPassword()),
                userRole,
                request.getDepartment() != null && !request.getDepartment().isBlank()
                        ? request.getDepartment()
                        : "Talent Acquisition"
        );
        return new UserResponse(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Invalid user ID provided: " + id);
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        return new UserResponse(user);
    }

    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Invalid user ID provided: " + id);
        }
        User existing = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));

        if (request.getName() != null && !request.getName().isBlank()) {
            existing.setName(request.getName());
        }
        if (request.getRole() != null) {
            existing.setRole(request.getRole());
        }
        if (request.getDepartment() != null) {
            existing.setDepartment(request.getDepartment());
        }
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            existing.setPassword(passwordEncoder.encode(request.getPassword()));
        }
        if (request.getActive() != null) {
            existing.setActive(request.getActive());
        }

        User updated = userRepository.save(existing);
        return new UserResponse(updated);
    }

    @Transactional
    public UserResponse updateUserStatus(Long id, boolean active, String actingAdminEmail) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Invalid user ID provided: " + id);
        }
        User existing = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        if (actingAdminEmail != null && actingAdminEmail.equalsIgnoreCase(existing.getEmail()) && !active) {
            throw new BadRequestException("Administrators cannot deactivate their own account");
        }
        existing.setActive(active);
        return new UserResponse(userRepository.save(existing));
    }

    @Transactional
    public void deleteUser(Long id) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Invalid user ID provided: " + id);
        }
        User existing = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        userRepository.delete(existing);
    }
}
