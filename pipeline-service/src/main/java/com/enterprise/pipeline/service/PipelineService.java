package com.enterprise.pipeline.service;

import com.enterprise.pipeline.dto.MoveStageRequest;
import com.enterprise.pipeline.entity.CandidatePipeline;
import com.enterprise.pipeline.entity.PipelineHistory;
import com.enterprise.pipeline.entity.PipelineStage;
import com.enterprise.pipeline.exception.BadRequestException;
import com.enterprise.pipeline.exception.ResourceNotFoundException;
import com.enterprise.pipeline.repository.CandidatePipelineRepository;
import com.enterprise.pipeline.repository.PipelineHistoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class PipelineService {

    private static final Logger log = LoggerFactory.getLogger(PipelineService.class);

    @Autowired
    private CandidatePipelineRepository candidatePipelineRepository;

    @Autowired
    private PipelineHistoryRepository pipelineHistoryRepository;

    @Autowired
    private StageTransitionValidator stageTransitionValidator;

    @Autowired(required = false)
    private RestTemplate restTemplate;

    @Transactional
    public CandidatePipeline createPipelineEntry(CandidatePipeline pipeline) {
        if (pipeline == null) {
            throw new BadRequestException("Pipeline payload cannot be null");
        }
        if (candidatePipelineRepository.existsByApplicationId(pipeline.getApplicationId())) {
            return candidatePipelineRepository.findByApplicationId(pipeline.getApplicationId()).orElse(pipeline);
        }
        CandidatePipeline saved = candidatePipelineRepository.save(pipeline);

        // Record initial stage history
        PipelineHistory history = new PipelineHistory(
                saved.getId(),
                null,
                saved.getCurrentStage(),
                saved.getAssignedRecruiterId() != null ? saved.getAssignedRecruiterId() : 1L,
                saved.getAssignedRecruiterName() != null ? saved.getAssignedRecruiterName() : "System Seeder",
                "Candidate pipeline record initialized."
        );
        pipelineHistoryRepository.save(history);

        return saved;
    }

    @Transactional(readOnly = true)
    public List<CandidatePipeline> getAllPipelines(Long jobId) {
        if (jobId != null) {
            return candidatePipelineRepository.findByJobId(jobId);
        }
        return candidatePipelineRepository.findAll();
    }

    @Transactional(readOnly = true)
    public CandidatePipeline getPipelineById(Long id) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Invalid pipeline ID provided: " + id);
        }
        return candidatePipelineRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Candidate Pipeline record not found with ID: " + id));
    }

    @Transactional(readOnly = true)
    public CandidatePipeline getPipelineByApplicationId(Long applicationId) {
        if (applicationId == null || applicationId <= 0) {
            throw new BadRequestException("Invalid application ID provided: " + applicationId);
        }
        return candidatePipelineRepository.findByApplicationId(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Candidate Pipeline record not found for Application ID: " + applicationId));
    }

    @Transactional
    public CandidatePipeline updatePipeline(Long id, CandidatePipeline updated) {
        CandidatePipeline existing = getPipelineById(id);
        if (updated.getCandidateName() != null) existing.setCandidateName(updated.getCandidateName());
        if (updated.getCandidateEmail() != null) existing.setCandidateEmail(updated.getCandidateEmail());
        if (updated.getSkills() != null) existing.setSkills(updated.getSkills());
        if (updated.getExperienceYears() != null) existing.setExperienceYears(updated.getExperienceYears());
        if (updated.getJobTitle() != null) existing.setJobTitle(updated.getJobTitle());
        if (updated.getAssignedRecruiterId() != null) existing.setAssignedRecruiterId(updated.getAssignedRecruiterId());
        if (updated.getAssignedRecruiterName() != null) existing.setAssignedRecruiterName(updated.getAssignedRecruiterName());
        if (updated.getCurrentStage() != null && updated.getCurrentStage() != existing.getCurrentStage()) {
            PipelineStage previousStage = existing.getCurrentStage();
            existing.setCurrentStage(updated.getCurrentStage());
            pipelineHistoryRepository.save(new PipelineHistory(
                    id,
                    previousStage,
                    updated.getCurrentStage(),
                    updated.getAssignedRecruiterId() != null ? updated.getAssignedRecruiterId() : 1L,
                    updated.getAssignedRecruiterName() != null ? updated.getAssignedRecruiterName() : "System",
                    "Pipeline record updated to " + updated.getCurrentStage()
            ));
        }
        return candidatePipelineRepository.save(existing);
    }

    @Transactional
    public void deletePipeline(Long id) {
        CandidatePipeline pipeline = getPipelineById(id);
        pipelineHistoryRepository.deleteByPipelineId(pipeline.getId());
        candidatePipelineRepository.delete(pipeline);
    }

    @Transactional
    public CandidatePipeline moveStage(Long pipelineId, MoveStageRequest request) {
        if (request == null || request.getToStage() == null) {
            throw new BadRequestException("Target stage (toStage) is required");
        }
        CandidatePipeline pipeline = getPipelineById(pipelineId);
        PipelineStage fromStage = pipeline.getCurrentStage();
        PipelineStage toStage = request.getToStage();

        if (!stageTransitionValidator.isValidTransition(fromStage, toStage, request.isForceMove())) {
            throw new IllegalArgumentException(String.format(
                    "Invalid stage transition from %s to %s. Stage movement must follow pipeline sequence or use force move.",
                    fromStage, toStage
            ));
        }

        pipeline.setCurrentStage(toStage);
        CandidatePipeline updatedPipeline = candidatePipelineRepository.save(pipeline);

        PipelineHistory history = new PipelineHistory(
                pipelineId,
                fromStage,
                toStage,
                request.getMovedByUserId() != null ? request.getMovedByUserId() : 1L,
                request.getMovedByName() != null ? request.getMovedByName() : "Recruiter",
                request.getComments() != null ? request.getComments() : "Moved candidate to " + toStage
        );
        pipelineHistoryRepository.save(history);

        notifyStageChange(updatedPipeline, fromStage, toStage);

        return updatedPipeline;
    }

    private void notifyStageChange(CandidatePipeline pipeline, PipelineStage fromStage, PipelineStage toStage) {
        if (restTemplate == null) {
            return;
        }
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("recipientId", pipeline.getAssignedRecruiterId() != null ? pipeline.getAssignedRecruiterId() : 3L);
            payload.put("recipientEmail", pipeline.getCandidateEmail() != null ? pipeline.getCandidateEmail() : "recruiter@company.com");
            payload.put("title", "Candidate Pipeline Update: " + (pipeline.getCandidateName() != null ? pipeline.getCandidateName() : "Candidate"));
            payload.put("message", String.format("Moved from %s to %s for %s.",
                    fromStage, toStage, pipeline.getJobTitle() != null ? pipeline.getJobTitle() : "requisition"));
            payload.put("type", "STAGE_CHANGE");
            restTemplate.postForEntity("http://NOTIFICATION-SERVICE/api/notifications", payload, Map.class);
        } catch (Exception ex) {
            log.warn("Notification Service unavailable during stage transition notification: {}", ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<PipelineHistory> getPipelineHistory(Long pipelineId) {
        getPipelineById(pipelineId);
        return pipelineHistoryRepository.findByPipelineIdOrderByTimestampDesc(pipelineId);
    }

    @Transactional(readOnly = true)
    public Map<String, List<CandidatePipeline>> getKanbanBoard(Long jobId) {
        List<CandidatePipeline> pipelines = getAllPipelines(jobId);
        Map<String, List<CandidatePipeline>> kanban = new LinkedHashMap<>();

        for (PipelineStage stage : PipelineStage.values()) {
            kanban.put(stage.name(), new ArrayList<>());
        }

        for (CandidatePipeline cp : pipelines) {
            kanban.computeIfAbsent(cp.getCurrentStage().name(), k -> new ArrayList<>()).add(cp);
        }

        return kanban;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAnalytics() {
        List<CandidatePipeline> all = candidatePipelineRepository.findAll();
        Map<String, Long> stageCounts = all.stream()
                .collect(Collectors.groupingBy(p -> p.getCurrentStage().name(), Collectors.counting()));

        // Ensure zero counts for missing stages
        for (PipelineStage stage : PipelineStage.values()) {
            stageCounts.putIfAbsent(stage.name(), 0L);
        }

        long totalCandidates = all.size();
        long hiredCount = stageCounts.getOrDefault("HIRED", 0L);
        long rejectedCount = stageCounts.getOrDefault("REJECTED", 0L);
        long activeCount = totalCandidates - hiredCount - rejectedCount;

        double conversionRate = totalCandidates > 0 ? ((double) hiredCount / totalCandidates) * 100 : 0.0;

        Map<String, Object> analytics = new HashMap<>();
        analytics.put("totalCandidates", totalCandidates);
        analytics.put("activeInPipeline", activeCount);
        analytics.put("hired", hiredCount);
        analytics.put("rejected", rejectedCount);
        analytics.put("conversionRatePercentage", Math.round(conversionRate * 100.0) / 100.0);
        analytics.put("stageCounts", stageCounts);

        return analytics;
    }
}
