package com.enterprise.auth.controller;

import com.enterprise.auth.dto.AuthResponse;
import com.enterprise.auth.dto.LoginRequest;
import com.enterprise.auth.dto.RegisterRequest;
import com.enterprise.auth.dto.UpdateUserRequest;
import com.enterprise.auth.dto.UserResponse;
import com.enterprise.auth.entity.Role;
import com.enterprise.auth.exception.BadRequestException;
import com.enterprise.auth.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private AuthService authService;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @GetMapping("/validate")
    public ResponseEntity<Map<String, Object>> validateToken(@RequestParam("token") String token) {
        boolean isValid = authService.validateToken(token);
        return ResponseEntity.ok(Map.of("valid", isValid));
    }

    @GetMapping("/users")
    public ResponseEntity<List<UserResponse>> getAllUsers() {
        return ResponseEntity.ok(authService.getAllUsers());
    }

    @GetMapping("/users/interviewers")
    public ResponseEntity<List<UserResponse>> getInterviewers() {
        return ResponseEntity.ok(authService.getActiveUsersByRole(Role.INTERVIEWER));
    }

    @GetMapping("/users/recruiters")
    public ResponseEntity<List<UserResponse>> getRecruiters() {
        return ResponseEntity.ok(authService.getActiveUsersByRole(Role.RECRUITER));
    }

    @PostMapping("/users")
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.createUserByAdmin(request));
    }

    @GetMapping("/users/{id}")
    public ResponseEntity<UserResponse> getUserById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(authService.getUserById(id));
    }

    @GetMapping("/users/email/{email}")
    public ResponseEntity<UserResponse> getUserByEmail(@PathVariable("email") String email) {
        return ResponseEntity.ok(authService.getUserByEmail(email));
    }

    @PutMapping("/users/{id}")
    public ResponseEntity<UserResponse> updateUser(
            @PathVariable("id") Long id,
            @Valid @RequestBody UpdateUserRequest request) {
        return ResponseEntity.ok(authService.updateUser(id, request));
    }

    @PatchMapping("/users/{id}/status")
    public ResponseEntity<UserResponse> updateUserStatus(
            @PathVariable("id") Long id,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        if (body == null) {
            throw new BadRequestException("Request body is required with 'active' boolean or 'status'");
        }
        Boolean active = null;
        Object activeVal = body.get("active");
        if (activeVal instanceof Boolean boolVal) {
            active = boolVal;
        } else if (activeVal != null) {
            active = Boolean.parseBoolean(activeVal.toString());
        } else if (body.get("status") != null) {
            String statusStr = body.get("status").toString().trim().toUpperCase();
            if ("ACTIVE".equals(statusStr)) active = true;
            else if ("INACTIVE".equals(statusStr)) active = false;
        }
        if (active == null) {
            throw new BadRequestException("Valid 'active' boolean (true/false) is required");
        }
        String actingEmail = authentication != null ? authentication.getName() : null;
        return ResponseEntity.ok(authService.updateUserStatus(id, active, actingEmail));
    }

    @DeleteMapping("/users/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable("id") Long id) {
        authService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }
}
