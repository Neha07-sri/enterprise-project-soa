package com.enterprise.application.repository;

import com.enterprise.application.entity.Application;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ApplicationRepository extends JpaRepository<Application, Long> {
    List<Application> findByCandidateId(Long candidateId);
    List<Application> findByJobId(Long jobId);
    List<Application> findByStatusIgnoreCase(String status);
    boolean existsByCandidateIdAndJobId(Long candidateId, Long jobId);
}
