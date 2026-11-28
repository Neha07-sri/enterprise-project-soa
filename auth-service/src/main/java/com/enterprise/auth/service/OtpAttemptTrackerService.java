package com.enterprise.auth.service;

import com.enterprise.auth.entity.PasswordResetToken;
import com.enterprise.auth.repository.PasswordResetTokenRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists failed OTP verification attempts in an independent transaction so
 * attempt counts are not lost when the caller throws a 4xx exception.
 */
@Service
public class OtpAttemptTrackerService {

    @Autowired
    private PasswordResetTokenRepository tokenRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int recordFailedAttempt(Long tokenId, int maxAttempts) {
        PasswordResetToken token = tokenRepository.findById(tokenId).orElse(null);
        if (token == null) {
            return maxAttempts;
        }
        int updatedAttempts = token.getAttemptCount() + 1;
        token.setAttemptCount(updatedAttempts);
        if (updatedAttempts >= maxAttempts) {
            token.setOtpUsed(true);
        }
        tokenRepository.save(token);
        return updatedAttempts;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markOtpUsed(Long tokenId) {
        tokenRepository.findById(tokenId).ifPresent(token -> {
            token.setOtpUsed(true);
            tokenRepository.save(token);
        });
    }
}
