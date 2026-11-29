package com.enterprise.application.service;

import com.enterprise.application.exception.ResourceNotFoundException;
import com.enterprise.application.exception.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * Eureka-aware inter-service HTTP client for validating candidates and jobs
 * and dispatching resilient event notifications.
 */
@Component
public class InterServiceClient {

    private static final Logger log = LoggerFactory.getLogger(InterServiceClient.class);

    @Autowired
    private RestTemplate restTemplate;

    public Map<String, Object> verifyCandidateExists(Long candidateId) {
        String url = "http://CANDIDATE-SERVICE/api/candidates/" + candidateId;
        try {
            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    url, HttpMethod.GET, null, new ParameterizedTypeReference<>() {});
            return response.getBody();
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Candidate not found with ID: " + candidateId);
        } catch (ResourceAccessException | HttpServerErrorException ex) {
            throw new ServiceUnavailableException(
                    "Candidate Service is currently unavailable. Please try again later.", ex);
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException(
                    "Failed to communicate with Candidate Service: " + ex.getMessage(), ex);
        }
    }

    public Map<String, Object> verifyJobExists(Long jobId) {
        String url = "http://JOB-SERVICE/api/jobs/" + jobId;
        try {
            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    url, HttpMethod.GET, null, new ParameterizedTypeReference<>() {});
            return response.getBody();
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Job Requisition not found with ID: " + jobId);
        } catch (ResourceAccessException | HttpServerErrorException ex) {
            throw new ServiceUnavailableException(
                    "Job Service is currently unavailable. Please try again later.", ex);
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException(
                    "Failed to communicate with Job Service: " + ex.getMessage(), ex);
        }
    }

    public void notifyApplicationCreated(Long recipientId, String recipientEmail, String candidateName, String jobTitle) {
        String url = "http://NOTIFICATION-SERVICE/api/notifications";
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("recipientId", recipientId != null ? recipientId : 3L);
            payload.put("recipientEmail", recipientEmail != null ? recipientEmail : "recruiter@company.com");
            payload.put("title", "New Candidate Application");
            payload.put("message", (candidateName != null ? candidateName : "A candidate")
                    + " applied for " + (jobTitle != null ? jobTitle : "a job requisition") + ".");
            payload.put("type", "APPLICATION_RECEIVED");
            restTemplate.postForEntity(url, payload, Map.class);
        } catch (Exception ex) {
            // Non-critical notification dispatch should not fail application creation
            log.warn("Notification Service unavailable while sending application event: {}", ex.getMessage());
        }
    }

    public void notifyCandidateStatusChange(Long candidateId,
                                            String candidateEmail,
                                            String candidateName,
                                            String jobTitle,
                                            String newStatus) {
        notifyCandidateStatusChange(candidateId, candidateEmail, candidateName, jobTitle, newStatus, null);
    }

    public void notifyCandidateStatusChange(Long candidateId,
                                            String candidateEmail,
                                            String candidateName,
                                            String jobTitle,
                                            String newStatus,
                                            String rejectionReason) {
        if (candidateEmail == null || candidateEmail.isBlank()) {
            return;
        }
        String url = "http://NOTIFICATION-SERVICE/api/notifications/status";
        try {
            String jobLabel = jobTitle != null && !jobTitle.isBlank() ? jobTitle : "your target role";
            String msg = String.format("Your application for %s is now in %s status.", jobLabel, newStatus);
            if ("REJECTED".equalsIgnoreCase(newStatus) && rejectionReason != null && !rejectionReason.isBlank()) {
                msg += " Feedback: " + rejectionReason.trim();
            }
            Map<String, Object> payload = new HashMap<>();
            payload.put("recipientId", candidateId);
            payload.put("recipientEmail", candidateEmail);
            payload.put("recipientName", candidateName != null && !candidateName.isBlank() ? candidateName : "Candidate");
            payload.put("title", "Application Status Updated: " + newStatus);
            payload.put("message", msg);
            payload.put("eventType", "APPLICATION_STATUS_UPDATED");
            payload.put("statusBadge", newStatus);
            payload.put("jobTitle", jobTitle);
            restTemplate.postForEntity(url, payload, Map.class);
        } catch (Exception ex) {
            log.warn("Notification Service unavailable while notifying candidate status update: {}", ex.getMessage());
        }
    }

    public void initializePipeline(com.enterprise.application.entity.Application app, Map<String, Object> candidateInfo) {
        if (app == null || app.getId() == null) {
            return;
        }
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("applicationId", app.getId());
            payload.put("candidateId", app.getCandidateId());
            payload.put("candidateName", app.getCandidateName());
            payload.put("candidateEmail", app.getCandidateEmail());
            payload.put("skills", candidateInfo != null && candidateInfo.get("skills") != null
                    ? candidateInfo.get("skills").toString() : "Java, SQL");
            Object exp = candidateInfo != null ? candidateInfo.get("experienceYears") : null;
            payload.put("experienceYears", exp instanceof Number n ? n.intValue() : 2);
            payload.put("jobId", app.getJobId());
            payload.put("jobTitle", app.getJobTitle());
            payload.put("currentStage", "APPLIED");
            payload.put("assignedRecruiterId", app.getRecruiterId() != null ? app.getRecruiterId() : 3L);
            payload.put("assignedRecruiterName", app.getRecruiterName() != null ? app.getRecruiterName() : "Lead Recruiter");
            restTemplate.postForEntity("http://PIPELINE-SERVICE/api/pipeline", payload, Map.class);
        } catch (Exception ex) {
            log.warn("Pipeline Service unavailable during automatic initialization for application {}: {}", app.getId(), ex.getMessage());
        }
    }

    public void syncPipelineStage(Long applicationId, String newStatus, String comments) {
        if (applicationId == null || newStatus == null || newStatus.isBlank()) {
            return;
        }
        try {
            String mappedStage = "IN_REVIEW".equalsIgnoreCase(newStatus) ? "SCREENING" : newStatus.toUpperCase();
            ResponseEntity<Map<String, Object>> pipeResp = restTemplate.exchange(
                    "http://PIPELINE-SERVICE/api/pipeline/application/" + applicationId,
                    HttpMethod.GET,
                    null,
                    new ParameterizedTypeReference<>() {});
            Map<String, Object> pipe = pipeResp.getBody();
            if (pipe == null || pipe.get("id") == null) {
                return;
            }
            Long pipelineId = Long.valueOf(pipe.get("id").toString());
            org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
            headers.set("X-Skip-Application-Sync", "true");
            Map<String, Object> moveBody = new HashMap<>();
            moveBody.put("targetStage", mappedStage);
            moveBody.put("comments", comments != null && !comments.isBlank() ? comments : "Synced from application status " + newStatus);
            moveBody.put("forceMove", true);
            org.springframework.http.HttpEntity<Map<String, Object>> entity = new org.springframework.http.HttpEntity<>(moveBody, headers);
            restTemplate.postForEntity("http://PIPELINE-SERVICE/api/pipeline/" + pipelineId + "/move", entity, Map.class);
        } catch (Exception ex) {
            log.warn("Could not sync Pipeline Service for application {}: {}", applicationId, ex.getMessage());
        }
    }
}
