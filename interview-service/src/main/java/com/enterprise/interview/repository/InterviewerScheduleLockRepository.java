package com.enterprise.interview.repository;

import com.enterprise.interview.entity.InterviewerScheduleLock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface InterviewerScheduleLockRepository extends JpaRepository<InterviewerScheduleLock, Long> {

    @Modifying
    @Query(value = "INSERT IGNORE INTO interviewer_schedule_locks (interviewer_id) VALUES (:interviewerId)", nativeQuery = true)
    void ensureLockRowExists(@Param("interviewerId") Long interviewerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM InterviewerScheduleLock l WHERE l.interviewerId = :interviewerId")
    Optional<InterviewerScheduleLock> findByInterviewerIdForUpdate(@Param("interviewerId") Long interviewerId);
}
