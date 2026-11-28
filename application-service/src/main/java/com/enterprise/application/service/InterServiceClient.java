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
}
