package com.enterprise.auth.controller;

import com.enterprise.auth.dto.*;
import com.enterprise.auth.entity.PasswordResetToken;
import com.enterprise.auth.entity.Role;
import com.enterprise.auth.repository.PasswordResetTokenRepository;
import com.enterprise.auth.repository.UserRepository;
import com.enterprise.auth.service.ForgotPasswordRateLimiter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ForgotPasswordControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetTokenRepository tokenRepository;

    @Autowired
    private ForgotPasswordRateLimiter rateLimiter;

    @MockBean
    private RestTemplate restTemplate;

    private String testEmail;

    @BeforeEach
    void setUp() throws Exception {
        rateLimiter.clear();
        testEmail = "fp.user." + System.nanoTime() + "@company.com";
        RegisterRequest reg = new RegisterRequest("FP Tester", testEmail, "oldPass123", Role.CANDIDATE, "Engineering");
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isCreated());
    }

    @SuppressWarnings("unchecked")
    private String captureOtpForRequest(String email) throws Exception {
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        when(restTemplate.postForEntity(
                eq("http://NOTIFICATION-SERVICE/api/notifications/email/otp"),
                payloadCaptor.capture(),
                eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("message", "OTP email dispatched successfully")));

        mockMvc.perform(post("/api/auth/forgot-password/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest(email))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cooldownSeconds").value(60));

        return payloadCaptor.getValue().get("otp").toString();
    }

    @Test
    void unregisteredEmailReturnsGenericSuccessWithoutCallingNotificationService() throws Exception {
        String missingEmail = "nonexistent." + System.nanoTime() + "@company.com";

        mockMvc.perform(post("/api/auth/forgot-password/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest(missingEmail))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("If an account exists for that email, a 6-digit verification code has been sent."));

        verifyNoInteractions(restTemplate);
    }

    @Test
    void emailDeliveryFailureRollsBackOtpAndReturns503() throws Exception {
        when(restTemplate.postForEntity(
                eq("http://NOTIFICATION-SERVICE/api/notifications/email/otp"),
                any(),
                eq(Map.class)))
                .thenThrow(new ResourceAccessException("Notification Service unreachable"));

        mockMvc.perform(post("/api/auth/forgot-password/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest(testEmail))))
                .andExpect(status().isServiceUnavailable());

        assertThat(tokenRepository.findTopByEmailAndOtpUsedFalseOrderByCreatedAtDesc(testEmail)).isEmpty();
    }

    @Test
    void fullOtpLifecycleCooldownResendInvalidationAndPasswordReset() throws Exception {
        String firstOtp = captureOtpForRequest(testEmail);
        assertThat(firstOtp).matches("^\\d{6}$");

        // Verify OTP is hashed in MySQL (never plaintext)
        PasswordResetToken stored = tokenRepository.findTopByEmailAndOtpUsedFalseOrderByCreatedAtDesc(testEmail).orElseThrow();
        assertThat(stored.getOtpHash()).isNotEqualTo(firstOtp);

        // 60-second resend cooldown enforced
        mockMvc.perform(post("/api/auth/forgot-password/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest(testEmail))))
                .andExpect(status().isTooManyRequests());

        // Simulate cooldown elapsed (>60s) and resend OTP
        stored.setLastSentAt(LocalDateTime.now().minusSeconds(65));
        tokenRepository.save(stored);
        rateLimiter.clear();

        String secondOtp = captureOtpForRequest(testEmail);
        assertThat(secondOtp).matches("^\\d{6}$");

        // Previous OTP is now invalid
        mockMvc.perform(post("/api/auth/forgot-password/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyOtpRequest(testEmail, firstOtp))))
                .andExpect(status().isBadRequest());

        // Verify correct second OTP -> returns single-use resetToken
        MvcResult verifyResult = mockMvc.perform(post("/api/auth/forgot-password/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyOtpRequest(testEmail, secondOtp))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resetToken").isNotEmpty())
                .andReturn();

        String resetToken = objectMapper.readTree(verifyResult.getResponse().getContentAsString())
                .get("resetToken").asText();

        // Password mismatch rejected
        mockMvc.perform(post("/api/auth/forgot-password/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ResetPasswordRequest(testEmail, resetToken, "newPass123", "different123"))))
                .andExpect(status().isBadRequest());

        // Successful password reset
        mockMvc.perform(post("/api/auth/forgot-password/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ResetPasswordRequest(testEmail, resetToken, "newPass123", "newPass123"))))
                .andExpect(status().isOk());

        // Single-use resetToken cannot be reused
        mockMvc.perform(post("/api/auth/forgot-password/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ResetPasswordRequest(testEmail, resetToken, "another123", "another123"))))
                .andExpect(status().isBadRequest());

        // Old password login fails (401)
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(testEmail, "oldPass123"))))
                .andExpect(status().isUnauthorized());

        // New password login succeeds (200 + JWT)
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(testEmail, "newPass123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void expiredOtpAndMaxFiveIncorrectAttemptsAreRejected() throws Exception {
        String otp = captureOtpForRequest(testEmail);
        String wrongOtp = otp.equals("000000") ? "111111" : "000000";

        // 4 wrong attempts -> 400
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(post("/api/auth/forgot-password/verify-otp")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new VerifyOtpRequest(testEmail, wrongOtp))))
                    .andExpect(status().isBadRequest());
        }

        // 5th wrong attempt -> 429 and locks OTP
        mockMvc.perform(post("/api/auth/forgot-password/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyOtpRequest(testEmail, wrongOtp))))
                .andExpect(status().isTooManyRequests());

        // Even the real OTP is now rejected after 5 failed attempts
        mockMvc.perform(post("/api/auth/forgot-password/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyOtpRequest(testEmail, otp))))
                .andExpect(status().isBadRequest());

        // Test expired OTP rejection
        rateLimiter.clear();
        PasswordResetToken latest = tokenRepository.findTopByEmailOrderByCreatedAtDesc(testEmail).orElseThrow();
        latest.setLastSentAt(LocalDateTime.now().minusSeconds(65));
        tokenRepository.save(latest);

        String freshOtp = captureOtpForRequest(testEmail);
        PasswordResetToken freshRecord = tokenRepository.findTopByEmailAndOtpUsedFalseOrderByCreatedAtDesc(testEmail).orElseThrow();
        freshRecord.setOtpExpiresAt(LocalDateTime.now().minusMinutes(1));
        tokenRepository.save(freshRecord);

        mockMvc.perform(post("/api/auth/forgot-password/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyOtpRequest(testEmail, freshOtp))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Verification code has expired. Please request a new OTP."));
    }
}
