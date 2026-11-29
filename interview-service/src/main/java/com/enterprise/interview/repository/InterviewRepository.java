package com.enterprise.interview.repository;

import com.enterprise.interview.entity.Interview;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InterviewRepository extends JpaRepository<Interview, Long> {
    List<Interview> findByApplicationId(Long applicationId);
    List<Interview> findByCandidateId(Long candidateId);
    List<Interview> findByInterviewerId(Long interviewerId);
    List<Interview> findByJobId(Long jobId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Interview i WHERE i.interviewerId = :interviewerId AND (i.status IS NULL OR UPPER(i.status) NOT IN ('CANCELLED', 'COMPLETED'))")
    List<Interview> findActiveInterviewsForInterviewerForUpdate(@Param("interviewerId") Long interviewerId);
}
