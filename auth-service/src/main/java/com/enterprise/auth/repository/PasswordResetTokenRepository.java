package com.enterprise.auth.repository;

import com.enterprise.auth.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findTopByEmailOrderByCreatedAtDesc(String email);

    Optional<PasswordResetToken> findTopByEmailAndOtpUsedFalseOrderByCreatedAtDesc(String email);

    Optional<PasswordResetToken> findByEmailAndResetTokenHashAndResetTokenUsedFalse(String email, String resetTokenHash);

    List<PasswordResetToken> findByEmail(String email);

    @Modifying
    @Query("DELETE FROM PasswordResetToken t WHERE t.otpExpiresAt < :cutoff AND (t.resetTokenExpiresAt IS NULL OR t.resetTokenExpiresAt < :cutoff)")
    int deleteExpiredRecords(@Param("cutoff") LocalDateTime cutoff);
}
