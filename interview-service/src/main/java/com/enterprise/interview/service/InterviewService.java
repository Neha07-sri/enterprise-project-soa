package com.enterprise.interview.service;

import com.enterprise.interview.entity.Interview;
import com.enterprise.interview.exception.BadRequestException;
import com.enterprise.interview.exception.ResourceNotFoundException;
import com.enterprise.interview.repository.InterviewRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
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
    private RestTemplate restTemplate;

    @Transactional
    public Interview scheduleInterview(Interview interview) {
        if (interview == null || interview.getApplicationId() == null || interview.getApplicationId() <= 0) {
            throw new BadRequestException("Valid application ID is required to schedule an interview");
        }
        Interview saved = interviewRepository.save(interview);
        notifyInterviewScheduled(saved);
        return saved;
    }

    private void notifyInterviewScheduled(Interview interview) {
        if (restTemplate == null) {
            return;
        }
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("recipientId", interview.getInterviewerId() != null ? interview.getInterviewerId() : 4L);
            payload.put("recipientEmail", "interviewer@company.com");
            payload.put("title", "Interview Scheduled: " + (interview.getCandidateName() != null ? interview.getCandidateName() : "Candidate"));
            payload.put("message", String.format("Interview (%s) scheduled for %s.",
                    interview.getInterviewType() != null ? interview.getInterviewType() : "TECHNICAL",
                    interview.getJobTitle() != null ? interview.getJobTitle() : "requisition"));
            payload.put("type", "INTERVIEW_SCHEDULED");
            restTemplate.postForEntity("http://NOTIFICATION-SERVICE/api/notifications", payload, Map.class);
        } catch (Exception ex) {
            log.warn("Notification Service unavailable while sending interview event: {}", ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<Interview> getAllInterviews() {
        return interviewRepository.findAll();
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

    @Transactional
    public Interview updateInterview(Long id, Interview updated) {
        Interview existing = getInterviewById(id);
        existing.setInterviewerId(updated.getInterviewerId());
        existing.setInterviewerName(updated.getInterviewerName());
        existing.setScheduledTime(updated.getScheduledTime());
        existing.setDurationMinutes(updated.getDurationMinutes());
        existing.setInterviewType(updated.getInterviewType());
        existing.setMeetingLink(updated.getMeetingLink());
        if (updated.getStatus() != null) {
            existing.setStatus(updated.getStatus());
        }
        return interviewRepository.save(existing);
    }

    @Transactional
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
        return interviewRepository.save(interview);
    }

    @Transactional
    public Interview cancelInterview(Long id, String reason) {
        Interview interview = getInterviewById(id);
        interview.setStatus("CANCELLED");
        interview.setFeedback("Cancelled: " + (reason != null ? reason : "No reason provided"));
        return interviewRepository.save(interview);
    }

    @Transactional
    public void deleteInterview(Long id) {
        Interview interview = getInterviewById(id);
        interviewRepository.delete(interview);
    }
}
