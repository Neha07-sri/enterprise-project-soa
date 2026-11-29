package com.enterprise.interview.service;

import com.enterprise.interview.dto.RescheduleInterviewRequest;
import com.enterprise.interview.entity.Interview;
import com.enterprise.interview.exception.BadRequestException;
import com.enterprise.interview.exception.ForbiddenException;
import com.enterprise.interview.exception.ResourceNotFoundException;
import com.enterprise.interview.repository.InterviewRepository;
import com.enterprise.interview.security.CallerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class InterviewService {

    private static final Logger log = LoggerFactory.getLogger(InterviewService.class);

    @Autowired
    private InterviewRepository interviewRepository;

    @Autowired(required = false)
    private InterviewBookingCoordinator bookingCoordinator;

    @Autowired(required = false)
    private RestTemplate restTemplate;

    public Interview scheduleInterview(Interview interview) {
        if (interview == null || interview.getApplicationId() == null || interview.getApplicationId() <= 0) {
            throw new BadRequestException("Valid application ID is required to schedule an interview");
        }

        enrichInterviewDetails(interview);

        Interview saved = bookingCoordinator != null
                ? bookingCoordinator.scheduleWithConflictLock(interview)
                : interviewRepository.save(interview);

        notifyInterviewer(saved,
                "Interview Scheduled: " + safeName(saved.getCandidateName(), "Candidate"),
                String.format("Interview (%s) scheduled for %s at %s.",
                        safeName(saved.getInterviewType(), "TECHNICAL"),
                        safeName(saved.getJobTitle(), "requisition"),
                        saved.getScheduledTime() != null ? saved.getScheduledTime().toString() : "TBD"),
                "INTERVIEW_SCHEDULED");

        notifyCandidateStatus(saved,
                "INTERVIEW_SCHEDULED",
                "Interview Scheduled: " + safeName(saved.getJobTitle(), "Your Application"),
                String.format("Your %s interview with %s has been scheduled.",
                        safeName(saved.getInterviewType(), "Technical"),
                        safeName(saved.getInterviewerName(), "the interview panel")),
                saved.getStatus());

        syncApplicationToInterview(saved);

        return saved;
    }

    @Transactional(readOnly = true)
    public List<Interview> getAllInterviews() {
        return interviewRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Interview> getInterviewsForCaller(CallerContext caller) {
        if (caller == null || caller.internalService() || caller.isStaff()) {
            return interviewRepository.findAll();
        }
        if (caller.isInterviewer()) {
            return interviewRepository.findAll().stream()
                    .filter(i -> isAssignedInterviewer(i, caller))
                    .toList();
        }
        if (caller.isCandidate()) {
            return interviewRepository.findAll().stream()
                    .filter(i -> isCandidateOwner(i, caller))
                    .toList();
        }
        return List.of();
    }

    public boolean isAssignedInterviewer(Interview interview, CallerContext caller) {
        if (interview == null || caller == null) return false;
        if (interview.getInterviewerId() != null && caller.userId() != null
                && interview.getInterviewerId().equals(caller.userId())) {
            return true;
        }
        return !isBlank(interview.getInterviewerEmail()) && !isBlank(caller.email())
                && interview.getInterviewerEmail().trim().equalsIgnoreCase(caller.email().trim());
    }

    public boolean isCandidateOwner(Interview interview, CallerContext caller) {
        if (interview == null || caller == null || isBlank(caller.email())) return false;
        if (!isBlank(interview.getCandidateEmail())) {
            return interview.getCandidateEmail().trim().equalsIgnoreCase(caller.email().trim());
        }
        return verifyCandidateEmailMatches(interview.getCandidateId(), caller.email());
    }

    public void verifyCandidateIdOwnership(Long candidateId, CallerContext caller) {
        if (caller == null || caller.internalService() || !caller.isCandidate()) {
            return;
        }
        if (!verifyCandidateEmailMatches(candidateId, caller.email())) {
            List<Interview> rows = interviewRepository.findByCandidateId(candidateId);
            boolean matchesSavedRow = !rows.isEmpty() && rows.stream().allMatch(i -> isCandidateOwner(i, caller));
            if (!matchesSavedRow) {
                throw new ForbiddenException("Access denied: you can only view your own interviews");
            }
        }
    }

    private boolean verifyCandidateEmailMatches(Long candidateId, String callerEmail) {
        if (restTemplate == null || candidateId == null || isBlank(callerEmail)) {
            return false;
        }
        try {
            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    "http://CANDIDATE-SERVICE/api/candidates/" + candidateId,
                    HttpMethod.GET, null, new ParameterizedTypeReference<>() {});
            Map<String, Object> candidate = response.getBody();
            if (candidate != null && candidate.get("email") != null) {
                return candidate.get("email").toString().trim().equalsIgnoreCase(callerEmail.trim());
            }
        } catch (Exception ex) {
            log.debug("Could not verify candidate ownership against CANDIDATE-SERVICE: {}", ex.getMessage());
        }
        return false;
    }

    @Transactional(readOnly = true)
    public Interview getInterviewById(Long id) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Invalid interview ID provided: " + id);
        }
        return interviewRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Interview record not found with ID: " + id));
    }

    @Transactional(readOnly = true)
    public List<Interview> getByApplicationId(Long applicationId) {
        if (applicationId == null || applicationId <= 0) {
            throw new BadRequestException("Invalid application ID provided: " + applicationId);
        }
        return interviewRepository.findByApplicationId(applicationId);
    }

    @Transactional(readOnly = true)
    public List<Interview> getByCandidateId(Long candidateId) {
        if (candidateId == null || candidateId <= 0) {
            throw new BadRequestException("Invalid candidate ID provided: " + candidateId);
        }
        return interviewRepository.findByCandidateId(candidateId);
    }

    @Transactional(readOnly = true)
    public List<Interview> getByInterviewerId(Long interviewerId) {
        if (interviewerId == null || interviewerId <= 0) {
            throw new BadRequestException("Invalid interviewer ID provided: " + interviewerId);
        }
        return interviewRepository.findByInterviewerId(interviewerId);
    }

    public Interview updateInterview(Long id, Interview updated) {
        if (updated == null) {
            throw new BadRequestException("Updated interview payload cannot be null");
        }
        if (bookingCoordinator != null) {
            return bookingCoordinator.updateWithConflictLock(id, updated);
        }
        Interview existing = getInterviewById(id);
        existing.setInterviewerId(updated.getInterviewerId());
        existing.setInterviewerName(updated.getInterviewerName());
        if (!isBlank(updated.getInterviewerEmail())) {
            existing.setInterviewerEmail(updated.getInterviewerEmail());
        }
        existing.setScheduledTime(updated.getScheduledTime());
        existing.setDurationMinutes(updated.getDurationMinutes());
        existing.setInterviewType(updated.getInterviewType());
        existing.setMeetingLink(updated.getMeetingLink());
        if (updated.getCandidateEmail() != null) {
            existing.setCandidateEmail(updated.getCandidateEmail());
        }
        if (updated.getNotes() != null) {
            existing.setNotes(updated.getNotes());
        }
        if (updated.getStatus() != null) {
            existing.setStatus(updated.getStatus());
        }
        return interviewRepository.save(existing);
    }

    public Interview rescheduleInterview(Long id, RescheduleInterviewRequest request) {
        if (request == null || request.getScheduledTime() == null) {
            throw new BadRequestException("New scheduledTime is required to reschedule an interview");
        }

        Interview saved;
        if (bookingCoordinator != null) {
            saved = bookingCoordinator.rescheduleWithConflictLock(id, request);
        } else {
            Interview existing = getInterviewById(id);
            if ("CANCELLED".equalsIgnoreCase(existing.getStatus()) || "COMPLETED".equalsIgnoreCase(existing.getStatus())) {
                throw new BadRequestException("Cannot reschedule an interview with status: " + existing.getStatus());
            }
            existing.setScheduledTime(request.getScheduledTime());
            if (request.getDurationMinutes() != null) {
                existing.setDurationMinutes(request.getDurationMinutes());
            }
            if (request.getMeetingLink() != null && !request.getMeetingLink().isBlank()) {
                existing.setMeetingLink(request.getMeetingLink());
            }
            if (request.getReason() != null && !request.getReason().isBlank()) {
                existing.setNotes("Rescheduled: " + request.getReason().trim());
            }
            existing.setStatus("RESCHEDULED");
            existing.setRescheduledCount((existing.getRescheduledCount() != null ? existing.getRescheduledCount() : 0) + 1);
            saved = interviewRepository.save(existing);
        }

        enrichInterviewDetails(saved);

        String reasonSuffix = (request.getReason() != null && !request.getReason().isBlank())
                ? " Reason: " + request.getReason().trim()
                : "";

        notifyInterviewer(saved,
                "Interview Rescheduled: " + safeName(saved.getCandidateName(), "Candidate"),
                String.format("Interview (%s) moved to %s.%s",
                        safeName(saved.getInterviewType(), "TECHNICAL"),
                        saved.getScheduledTime() != null ? saved.getScheduledTime().toString() : "TBD",
                        reasonSuffix),
                "INTERVIEW_RESCHEDULED");

        notifyCandidateStatus(saved,
                "INTERVIEW_RESCHEDULED",
                "Interview Rescheduled: " + safeName(saved.getJobTitle(), "Your Application"),
                String.format("Your %s interview has been rescheduled to %s.%s",
                        safeName(saved.getInterviewType(), "Technical"),
                        saved.getScheduledTime() != null ? saved.getScheduledTime().toString() : "the updated slot",
                        reasonSuffix),
                saved.getStatus());

        return saved;
    }

    public Interview submitFeedback(Long id, Map<String, Object> body) {
        if (body == null) {
            throw new BadRequestException("Feedback payload cannot be empty");
        }
        Interview interview = getInterviewById(id);
        String feedback = "";
        if (body.get("feedback") != null) {
            feedback = body.get("feedback").toString();
        } else if (body.get("detailedFeedback") != null) {
            String rec = body.get("recommendation") != null ? body.get("recommendation").toString() : "SELECT";
            String str = body.get("strengths") != null ? body.get("strengths").toString() : "";
            String det = body.get("detailedFeedback").toString();
            feedback = String.format("[%s] Strengths: %s. Notes: %s", rec, str, det);
        }

        Integer rating = 4;
        try {
            if (body.get("rating") != null) {
                rating = Integer.valueOf(body.get("rating").toString());
            } else if (body.get("overallRating") != null) {
                rating = (int) Math.round(Double.parseDouble(body.get("overallRating").toString()));
            }
        } catch (NumberFormatException ex) {
            throw new BadRequestException("Rating must be a valid number between 1 and 5");
        }

        if (rating < 1 || rating > 5) {
            throw new BadRequestException("Rating must be between 1 and 5");
        }

        String status = body.get("status") != null ? body.get("status").toString() : "COMPLETED";

        interview.setFeedback(feedback);
        interview.setRating(rating);
        interview.setStatus(status);
        Interview saved = interviewRepository.save(interview);

        enrichInterviewDetails(saved);
        notifyCandidateStatus(saved,
                "INTERVIEW_EVALUATED",
                "Interview Evaluation Completed: " + safeName(saved.getJobTitle(), "Your Application"),
                String.format("Your %s interview evaluation has been completed. Our recruitment team will update your next steps shortly.",
                        safeName(saved.getInterviewType(), "interview")),
                saved.getStatus());

        return saved;
    }

    public Interview cancelInterview(Long id, String reason) {
        Interview interview = getInterviewById(id);
        String safeReason = (reason != null && !reason.isBlank()) ? reason.trim() : "Cancelled by recruitment team";
        interview.setStatus("CANCELLED");
        interview.setFeedback("Cancelled: " + safeReason);
        interview.setNotes("Cancelled: " + safeReason);
        Interview saved = interviewRepository.save(interview);

        enrichInterviewDetails(saved);
        notifyInterviewer(saved,
                "Interview Cancelled: " + safeName(saved.getCandidateName(), "Candidate"),
                "Interview cancelled. Reason: " + safeReason,
                "INTERVIEW_CANCELLED");

        notifyCandidateStatus(saved,
                "INTERVIEW_CANCELLED",
                "Interview Cancelled: " + safeName(saved.getJobTitle(), "Your Application"),
                "Your scheduled interview was cancelled. Reason: " + safeReason,
                saved.getStatus());

        return saved;
    }

    @Transactional
    public void deleteInterview(Long id) {
        Interview interview = getInterviewById(id);
        interviewRepository.delete(interview);
    }

    private void enrichInterviewDetails(Interview interview) {
        if (restTemplate == null) {
            return;
        }
        if (interview.getCandidateId() != null
                && (isBlank(interview.getCandidateEmail()) || isBlank(interview.getCandidateName()))) {
            try {
                ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                        "http://CANDIDATE-SERVICE/api/candidates/" + interview.getCandidateId(),
                        HttpMethod.GET, null, new ParameterizedTypeReference<>() {});
                Map<String, Object> candidate = response.getBody();
                if (candidate != null) {
                    if (isBlank(interview.getCandidateEmail()) && candidate.get("email") != null) {
                        interview.setCandidateEmail(candidate.get("email").toString());
                    }
                    if (isBlank(interview.getCandidateName()) && candidate.get("fullName") != null) {
                        interview.setCandidateName(candidate.get("fullName").toString());
                    }
                }
            } catch (Exception ex) {
                log.debug("Could not enrich candidate details from CANDIDATE-SERVICE: {}", ex.getMessage());
            }
        }
        if (interview.getJobId() != null && isBlank(interview.getJobTitle())) {
            try {
                ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                        "http://JOB-SERVICE/api/jobs/" + interview.getJobId(),
                        HttpMethod.GET, null, new ParameterizedTypeReference<>() {});
                Map<String, Object> job = response.getBody();
                if (job != null && job.get("title") != null) {
                    interview.setJobTitle(job.get("title").toString());
                }
            } catch (Exception ex) {
                log.debug("Could not enrich job details from JOB-SERVICE: {}", ex.getMessage());
            }
        }
    }

    private void notifyInterviewer(Interview interview, String title, String message, String type) {
        if (restTemplate == null) {
            return;
        }
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("recipientId", interview.getInterviewerId() != null ? interview.getInterviewerId() : 4L);
            payload.put("recipientEmail", !isBlank(interview.getInterviewerEmail())
                    ? interview.getInterviewerEmail().trim()
                    : "interviewer@company.com");
            payload.put("title", title);
            payload.put("message", message);
            payload.put("type", type);
            restTemplate.postForEntity("http://NOTIFICATION-SERVICE/api/notifications", payload, Map.class);
        } catch (Exception ex) {
            log.warn("Notification Service unavailable while notifying interviewer: {}", ex.getMessage());
        }
    }

    private void syncApplicationToInterview(Interview interview) {
        if (restTemplate == null || interview.getApplicationId() == null) {
            return;
        }
        try {
            Map<String, String> syncBody = new HashMap<>();
            syncBody.put("status", "INTERVIEW");
            syncBody.put("notes", "Interview scheduled (" + safeName(interview.getInterviewType(), "TECHNICAL") + ")");
            syncBody.put("syncPipeline", "true");
            restTemplate.postForEntity(
                    "http://APPLICATION-SERVICE/api/applications/" + interview.getApplicationId() + "/sync-status",
                    syncBody,
                    Map.class
            );
        } catch (Exception ex) {
            log.debug("Could not sync application status to INTERVIEW for application {}: {}",
                    interview.getApplicationId(), ex.getMessage());
        }
    }

    private void notifyCandidateStatus(Interview interview,
                                       String eventType,
                                       String title,
                                       String message,
                                       String statusBadge) {
        if (restTemplate == null || isBlank(interview.getCandidateEmail())) {
            return;
        }
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("recipientId", interview.getCandidateId());
            payload.put("recipientEmail", interview.getCandidateEmail());
            payload.put("recipientName", safeName(interview.getCandidateName(), "Candidate"));
            payload.put("title", title);
            payload.put("message", message);
            payload.put("eventType", eventType);
            payload.put("statusBadge", statusBadge);
            payload.put("jobTitle", interview.getJobTitle());
            payload.put("scheduledTime", interview.getScheduledTime() != null ? interview.getScheduledTime().toString() : null);
            payload.put("meetingLink", interview.getMeetingLink());
            restTemplate.postForEntity("http://NOTIFICATION-SERVICE/api/notifications/status", payload, Map.class);
        } catch (Exception ex) {
            log.warn("Notification Service unavailable while notifying candidate {}: {}",
                    interview.getCandidateEmail(), ex.getMessage());
        }
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private String safeName(String value, String fallback) {
        return (value != null && !value.isBlank()) ? value : fallback;
    }
}
