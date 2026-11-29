package com.enterprise.interview.controller;

import com.enterprise.interview.dto.RescheduleInterviewRequest;
import com.enterprise.interview.entity.Interview;
import com.enterprise.interview.exception.ForbiddenException;
import com.enterprise.interview.security.CallerAuthService;
import com.enterprise.interview.security.CallerContext;
import com.enterprise.interview.service.InterviewService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/interviews")
public class InterviewController {

    @Autowired
    private InterviewService interviewService;

    @Autowired
    private CallerAuthService callerAuthService;

    @PostMapping
    public ResponseEntity<Interview> scheduleInterview(@Valid @RequestBody Interview interview, HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only Recruiters, HR Managers, or Admins can schedule interviews");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(interviewService.scheduleInterview(interview));
    }

    @GetMapping
    public ResponseEntity<List<Interview>> getAllInterviews(HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        return ResponseEntity.ok(interviewService.getInterviewsForCaller(caller));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Interview> getInterviewById(@PathVariable("id") Long id, HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        Interview interview = interviewService.getInterviewById(id);
        if (!caller.internalService() && !caller.isStaff()) {
            if (caller.isInterviewer() && !interviewService.isAssignedInterviewer(interview, caller)) {
                throw new ForbiddenException("Access denied: this interview is not assigned to you");
            }
            if (caller.isCandidate() && !interviewService.isCandidateOwner(interview, caller)) {
                throw new ForbiddenException("Access denied: you can only view your own interviews");
            }
        }
        return ResponseEntity.ok(interview);
    }

    @GetMapping("/application/{applicationId}")
    public ResponseEntity<List<Interview>> getByApplicationId(
            @PathVariable("applicationId") Long applicationId,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        List<Interview> list = interviewService.getByApplicationId(applicationId);
        if (!caller.internalService() && !caller.isStaff()) {
            if (caller.isInterviewer()) {
                return ResponseEntity.ok(list.stream().filter(i -> interviewService.isAssignedInterviewer(i, caller)).toList());
            }
            if (caller.isCandidate()) {
                return ResponseEntity.ok(list.stream().filter(i -> interviewService.isCandidateOwner(i, caller)).toList());
            }
        }
        return ResponseEntity.ok(list);
    }

    @GetMapping("/candidate/{candidateId}")
    public ResponseEntity<List<Interview>> getByCandidateId(
            @PathVariable("candidateId") Long candidateId,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && caller.isCandidate()) {
            interviewService.verifyCandidateIdOwnership(candidateId, caller);
        }
        List<Interview> list = interviewService.getByCandidateId(candidateId);
        if (!caller.internalService() && caller.isInterviewer()) {
            return ResponseEntity.ok(list.stream().filter(i -> interviewService.isAssignedInterviewer(i, caller)).toList());
        }
        return ResponseEntity.ok(list);
    }

    @GetMapping("/interviewer/{interviewerId}")
    public ResponseEntity<List<Interview>> getByInterviewerId(
            @PathVariable("interviewerId") Long interviewerId,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && caller.isCandidate()) {
            throw new ForbiddenException("Access denied: candidates cannot query interviewer schedules");
        }
        if (!caller.internalService() && caller.isInterviewer()
                && (caller.userId() == null || !caller.userId().equals(interviewerId))) {
            throw new ForbiddenException("Access denied: you can only query your own interview schedule");
        }
        return ResponseEntity.ok(interviewService.getByInterviewerId(interviewerId));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Interview> updateInterview(
            @PathVariable("id") Long id,
            @Valid @RequestBody Interview interview,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only Recruiters, HR Managers, or Admins can edit interview schedules");
        }
        return ResponseEntity.ok(interviewService.updateInterview(id, interview));
    }

    @PutMapping("/{id}/reschedule")
    public ResponseEntity<Interview> rescheduleInterview(
            @PathVariable("id") Long id,
            @Valid @RequestBody RescheduleInterviewRequest rescheduleRequest,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only Recruiters, HR Managers, or Admins can reschedule interviews");
        }
        return ResponseEntity.ok(interviewService.rescheduleInterview(id, rescheduleRequest));
    }

    @PutMapping("/{id}/feedback")
    public ResponseEntity<Interview> submitFeedback(
            @PathVariable("id") Long id,
            @RequestBody Map<String, Object> body,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService()) {
            String role = caller.normalizedRole();
            if ("CANDIDATE".equals(role) || "RECRUITER".equals(role)) {
                throw new ForbiddenException("Only the assigned Interviewer, HR Manager, or Admin can submit evaluation scorecards");
            }
            if (caller.isInterviewer()) {
                Interview target = interviewService.getInterviewById(id);
                if (!interviewService.isAssignedInterviewer(target, caller)) {
                    throw new ForbiddenException("Access denied: only the assigned interviewer can submit feedback for this interview");
                }
            }
        }
        return ResponseEntity.ok(interviewService.submitFeedback(id, body));
    }

    @PutMapping("/{id}/cancel")
    public ResponseEntity<Interview> cancelInterview(
            @PathVariable("id") Long id,
            @RequestBody(required = false) Map<String, String> body,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only Recruiters, HR Managers, or Admins can cancel interviews");
        }
        String reason = (body != null && body.containsKey("reason")) ? body.get("reason") : "Cancelled by user";
        return ResponseEntity.ok(interviewService.cancelInterview(id, reason));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteInterview(@PathVariable("id") Long id, HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only Recruiters, HR Managers, or Admins can delete interviews");
        }
        interviewService.deleteInterview(id);
        return ResponseEntity.noContent().build();
    }
}
