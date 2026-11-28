package com.enterprise.auth.service;

import com.enterprise.auth.dto.*;
import com.enterprise.auth.entity.PasswordResetToken;
import com.enterprise.auth.entity.User;
import com.enterprise.auth.exception.BadRequestException;
import com.enterprise.auth.exception.ServiceUnavailableException;
import com.enterprise.auth.exception.TooManyRequestsException;
import com.enterprise.auth.repository.PasswordResetTokenRepository;
import com.enterprise.auth.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class ForgotPasswordService {

    private static final Logger log = LoggerFactory.getLogger(ForgotPasswordService.class);

    public static final int OTP_EXPIRY_MINUTES = 5;
    public static final int RESEND_COOLDOWN_SECONDS = 60;
    public static final int MAX_OTP_ATTEMPTS = 5;
    public static final int RESET_TOKEN_EXPIRY_MINUTES = 10;

    private static final String GENERIC_OTP_SENT_MESSAGE =
            "If an account exists for that email, a 6-digit verification code has been sent.";

    private final SecureRandom secureRandom = new SecureRandom();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetTokenRepository tokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ForgotPasswordRateLimiter rateLimiter;

    @Autowired
    private OtpAttemptTrackerService attemptTrackerService;

    @Autowired
    private RestTemplate restTemplate;

    @Transactional
    public ForgotPasswordMessageResponse requestOtp(ForgotPasswordRequest request, String clientIp) {
        String normalizedEmail = normalizeEmail(request.getEmail());
        rateLimiter.checkRequestAllowed(normalizedEmail, clientIp, RESEND_COOLDOWN_SECONDS);

        Optional<User> userOpt = userRepository.findByEmail(normalizedEmail);
        if (userOpt.isEmpty()) {
            // Do not reveal account existence; record cooldown uniformly
            rateLimiter.recordRequestDispatched(normalizedEmail, clientIp);
            return new ForgotPasswordMessageResponse(GENERIC_OTP_SENT_MESSAGE, RESEND_COOLDOWN_SECONDS);
        }

        User user = userOpt.get();

        // Enforce 60-second resend cooldown against latest persisted token
        Optional<PasswordResetToken> latestTokenOpt = tokenRepository.findTopByEmailOrderByCreatedAtDesc(normalizedEmail);
        if (latestTokenOpt.isPresent()) {
            LocalDateTime lastSent = latestTokenOpt.get().getLastSentAt();
            long elapsed = Duration.between(lastSent, LocalDateTime.now()).getSeconds();
            if (elapsed >= 0 && elapsed < RESEND_COOLDOWN_SECONDS) {
                long remaining = RESEND_COOLDOWN_SECONDS - elapsed;
                throw new TooManyRequestsException("Please wait " + remaining + " seconds before requesting a new OTP.");
            }
        }

        // Invalidate all previous active OTPs / reset tokens for this email
        List<PasswordResetToken> previousTokens = tokenRepository.findByEmail(normalizedEmail);
        for (PasswordResetToken prev : previousTokens) {
            prev.setOtpUsed(true);
            prev.setResetTokenUsed(true);
        }
        if (!previousTokens.isEmpty()) {
            tokenRepository.saveAll(previousTokens);
        }

        String otp = generateSixDigitOtp();
        LocalDateTime now = LocalDateTime.now();

        PasswordResetToken resetRecord = new PasswordResetToken();
        resetRecord.setEmail(normalizedEmail);
        resetRecord.setOtpHash(passwordEncoder.encode(otp));
        resetRecord.setOtpExpiresAt(now.plusMinutes(OTP_EXPIRY_MINUTES));
        resetRecord.setAttemptCount(0);
        resetRecord.setOtpUsed(false);
        resetRecord.setLastSentAt(now);
        resetRecord.setResetTokenUsed(false);
        tokenRepository.save(resetRecord);

        // Deliver OTP via Notification Service; failure rolls back transaction so false success is never returned
        dispatchOtpViaNotificationService(user.getEmail(), user.getName(), otp);

        rateLimiter.recordRequestDispatched(normalizedEmail, clientIp);
        return new ForgotPasswordMessageResponse(GENERIC_OTP_SENT_MESSAGE, RESEND_COOLDOWN_SECONDS);
    }

    @Transactional
    public VerifyOtpResponse verifyOtp(VerifyOtpRequest request, String clientIp) {
        String normalizedEmail = normalizeEmail(request.getEmail());
        rateLimiter.checkAndRecordVerifyAttempt(normalizedEmail, clientIp);

        PasswordResetToken token = tokenRepository.findTopByEmailAndOtpUsedFalseOrderByCreatedAtDesc(normalizedEmail)
                .orElseThrow(() -> new BadRequestException("Invalid or expired verification code. Please request a new OTP."));

        if (token.getAttemptCount() >= MAX_OTP_ATTEMPTS) {
            attemptTrackerService.markOtpUsed(token.getId());
            throw new TooManyRequestsException("Maximum OTP verification attempts exceeded. Please request a new OTP.");
        }

        if (LocalDateTime.now().isAfter(token.getOtpExpiresAt())) {
            attemptTrackerService.markOtpUsed(token.getId());
            throw new BadRequestException("Verification code has expired. Please request a new OTP.");
        }

        if (!passwordEncoder.matches(request.getOtp(), token.getOtpHash())) {
            int attempts = attemptTrackerService.recordFailedAttempt(token.getId(), MAX_OTP_ATTEMPTS);
            if (attempts >= MAX_OTP_ATTEMPTS) {
                throw new TooManyRequestsException("Maximum OTP verification attempts exceeded. Please request a new OTP.");
            }
            int remaining = MAX_OTP_ATTEMPTS - attempts;
            throw new BadRequestException("Invalid verification code. " + remaining + " attempt(s) remaining.");
        }

        // OTP valid -> single-use lock & issue short-lived reset authorization token
        String rawResetToken = generateResetToken();
        token.setOtpUsed(true);
        token.setResetTokenHash(sha256Hex(rawResetToken));
        token.setResetTokenExpiresAt(LocalDateTime.now().plusMinutes(RESET_TOKEN_EXPIRY_MINUTES));
        token.setResetTokenUsed(false);
        tokenRepository.save(token);

        return new VerifyOtpResponse(
                "OTP verified successfully. You may now reset your password.",
                rawResetToken,
                RESET_TOKEN_EXPIRY_MINUTES * 60L
        );
    }

    @Transactional
    public ForgotPasswordMessageResponse resetPassword(ResetPasswordRequest request) {
        String normalizedEmail = normalizeEmail(request.getEmail());

        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("New password and confirm password do not match.");
        }

        String tokenHash = sha256Hex(request.getResetToken());
        PasswordResetToken resetRecord = tokenRepository
                .findByEmailAndResetTokenHashAndResetTokenUsedFalse(normalizedEmail, tokenHash)
                .orElseThrow(() -> new BadRequestException("Invalid or already used password reset authorization."));

        if (resetRecord.getResetTokenExpiresAt() == null
                || LocalDateTime.now().isAfter(resetRecord.getResetTokenExpiresAt())) {
            resetRecord.setResetTokenUsed(true);
            tokenRepository.save(resetRecord);
            throw new BadRequestException("Password reset authorization has expired. Please restart the forgot-password process.");
        }

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new BadRequestException("Unable to complete password reset for the specified account."));

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        // Invalidate all OTPs and reset authorizations for this email
        List<PasswordResetToken> allTokens = tokenRepository.findByEmail(normalizedEmail);
        for (PasswordResetToken t : allTokens) {
            t.setOtpUsed(true);
            t.setResetTokenUsed(true);
        }
        tokenRepository.saveAll(allTokens);

        return new ForgotPasswordMessageResponse("Password reset successful. Please sign in with your new password.", 0);
    }

    @Scheduled(fixedDelay = 300_000)
    @Transactional
    public void cleanupExpiredTokens() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(30);
        int deleted = tokenRepository.deleteExpiredRecords(cutoff);
        if (deleted > 0) {
            log.info("Cleaned up {} expired password reset records.", deleted);
        }
    }

    private void dispatchOtpViaNotificationService(String email, String name, String otp) {
        String url = "http://NOTIFICATION-SERVICE/api/notifications/email/otp";
        Map<String, Object> payload = new HashMap<>();
        payload.put("email", email);
        payload.put("recipientName", name != null ? name : "TalentFlow User");
        payload.put("otp", otp);
        payload.put("expiryMinutes", OTP_EXPIRY_MINUTES);

        try {
            restTemplate.postForEntity(url, payload, Map.class);
        } catch (HttpStatusCodeException ex) {
            String detail = extractErrorMessage(ex.getResponseBodyAsString());
            log.error("Notification Service failed to deliver OTP email to {}: status={}", email, ex.getStatusCode());
            throw new ServiceUnavailableException(
                    detail != null ? detail : "Unable to deliver OTP email. Please verify email configuration.", ex);
        } catch (ResourceAccessException ex) {
            log.error("Notification Service unreachable while sending OTP email to {}", email);
            throw new ServiceUnavailableException(
                    "Notification Service is currently unavailable. OTP email could not be delivered.", ex);
        } catch (RestClientException ex) {
            log.error("Unexpected communication error sending OTP email to {}: {}", email, ex.getMessage());
            throw new ServiceUnavailableException(
                    "Failed to send OTP email via Notification Service.", ex);
        }
    }

    private String extractErrorMessage(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(responseBody);
            if (node.has("message") && !node.get("message").asText().isBlank()) {
                return node.get("message").asText();
            }
        } catch (Exception ignored) {
            // Ignore malformed response body
        }
        return null;
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private String generateSixDigitOtp() {
        int code = 100_000 + secureRandom.nextInt(900_000);
        return String.valueOf(code);
    }

    private String generateResetToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }
}
