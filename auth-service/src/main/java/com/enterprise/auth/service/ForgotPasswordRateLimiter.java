package com.enterprise.auth.service;

import com.enterprise.auth.exception.TooManyRequestsException;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * In-memory sliding-window and cooldown rate limiter for forgot-password OTP requests
 * and verification attempts.
 */
@Component
public class ForgotPasswordRateLimiter {

    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int MAX_OTP_REQUESTS_PER_EMAIL = 5;
    private static final int MAX_OTP_REQUESTS_PER_IP = 15;
    private static final int MAX_VERIFY_ATTEMPTS_PER_KEY = 15;

    private final Map<String, Deque<Instant>> requestTimestamps = new ConcurrentHashMap<>();
    private final Map<String, Deque<Instant>> verifyTimestamps = new ConcurrentHashMap<>();
    private final Map<String, Instant> lastEmailRequestAt = new ConcurrentHashMap<>();

    public void checkRequestAllowed(String normalizedEmail, String clientIp, int cooldownSeconds) {
        Instant now = Instant.now();

        Instant lastSent = lastEmailRequestAt.get(normalizedEmail);
        if (lastSent != null) {
            long elapsed = Duration.between(lastSent, now).getSeconds();
            if (elapsed < cooldownSeconds) {
                long remaining = cooldownSeconds - elapsed;
                throw new TooManyRequestsException("Please wait " + remaining + " seconds before requesting a new OTP.");
            }
        }

        enforceWindowLimit(requestTimestamps, "email:" + normalizedEmail, MAX_OTP_REQUESTS_PER_EMAIL, now,
                "Too many OTP requests for this email. Please try again later.");

        if (clientIp != null && !clientIp.isBlank()) {
            enforceWindowLimit(requestTimestamps, "ip:" + clientIp, MAX_OTP_REQUESTS_PER_IP, now,
                    "Too many OTP requests from this network. Please try again later.");
        }
    }

    public void recordRequestDispatched(String normalizedEmail, String clientIp) {
        Instant now = Instant.now();
        lastEmailRequestAt.put(normalizedEmail, now);
        recordTimestamp(requestTimestamps, "email:" + normalizedEmail, now);
        if (clientIp != null && !clientIp.isBlank()) {
            recordTimestamp(requestTimestamps, "ip:" + clientIp, now);
        }
    }

    public void checkAndRecordVerifyAttempt(String normalizedEmail, String clientIp) {
        Instant now = Instant.now();
        enforceAndRecord(verifyTimestamps, "verify-email:" + normalizedEmail, MAX_VERIFY_ATTEMPTS_PER_KEY, now,
                "Too many verification attempts. Please request a new OTP or try again later.");
        if (clientIp != null && !clientIp.isBlank()) {
            enforceAndRecord(verifyTimestamps, "verify-ip:" + clientIp, MAX_VERIFY_ATTEMPTS_PER_KEY * 2, now,
                    "Too many verification attempts from this network. Please try again later.");
        }
    }

    public void clear() {
        requestTimestamps.clear();
        verifyTimestamps.clear();
        lastEmailRequestAt.clear();
    }

    private void enforceWindowLimit(Map<String, Deque<Instant>> store, String key, int maxCount, Instant now, String msg) {
        Deque<Instant> deque = store.computeIfAbsent(key, k -> new ConcurrentLinkedDeque<>());
        synchronized (deque) {
            pruneExpired(deque, now);
            if (deque.size() >= maxCount) {
                throw new TooManyRequestsException(msg);
            }
        }
    }

    private void recordTimestamp(Map<String, Deque<Instant>> store, String key, Instant now) {
        Deque<Instant> deque = store.computeIfAbsent(key, k -> new ConcurrentLinkedDeque<>());
        synchronized (deque) {
            pruneExpired(deque, now);
            deque.addLast(now);
        }
    }

    private void enforceAndRecord(Map<String, Deque<Instant>> store, String key, int maxCount, Instant now, String msg) {
        Deque<Instant> deque = store.computeIfAbsent(key, k -> new ConcurrentLinkedDeque<>());
        synchronized (deque) {
            pruneExpired(deque, now);
            if (deque.size() >= maxCount) {
                throw new TooManyRequestsException(msg);
            }
            deque.addLast(now);
        }
    }

    private void pruneExpired(Deque<Instant> deque, Instant now) {
        Instant cutoff = now.minus(WINDOW);
        while (!deque.isEmpty() && deque.peekFirst().isBefore(cutoff)) {
            deque.pollFirst();
        }
    }
}
