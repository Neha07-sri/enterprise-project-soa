package com.enterprise.application.controller;

import com.enterprise.application.entity.Application;
import com.enterprise.application.exception.BadRequestException;
import com.enterprise.application.exception.ForbiddenException;
import com.enterprise.application.security.CallerAuthService;
import com.enterprise.application.security.CallerContext;
import com.enterprise.application.service.ApplicationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/applications")
public class ApplicationController {

    @Autowired
    private ApplicationService applicationService;

    @Autowired
    private CallerAuthService callerAuthService;

    @PostMapping
    public ResponseEntity<Application> createApplication(@Valid @RequestBody Application application, HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            if (!caller.isCandidate()) {
                throw new ForbiddenException("Insufficient permissions to create applications");
            }
            applicationService.verifyCandidateOwnership(application.getCandidateId(), caller.email());
            application.setCandidateEmail(caller.email());
            application.setStatus("APPLIED");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(applicationService.createApplication(application));
    }

    @GetMapping
    public ResponseEntity<List<Application>> getAllApplications(
            @RequestParam(name = "status", required = false) String status,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff() && !caller.isInterviewer()) {
            throw new ForbiddenException("Access denied: candidates cannot list all applications");
        }
        return ResponseEntity.ok(applicationService.getAllApplications(status));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Application> getApplicationById(@PathVariable("id") Long id, HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        Application app = applicationService.getApplicationById(id);
        if (!caller.internalService() && caller.isCandidate()) {
            if (app.getCandidateEmail() == null || !app.getCandidateEmail().trim().equalsIgnoreCase(caller.email())) {
                throw new ForbiddenException("Access denied: you can only view your own applications");
            }
        }
        return ResponseEntity.ok(app);
    }

    @GetMapping("/candidate/{candidateId}")
    public ResponseEntity<List<Application>> getByCandidateId(
            @PathVariable("candidateId") Long candidateId,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && caller.isCandidate()) {
            applicationService.verifyCandidateOwnership(candidateId, caller.email());
        }
        return ResponseEntity.ok(applicationService.getApplicationsByCandidateId(candidateId));
    }

    @GetMapping("/job/{jobId}")
    public ResponseEntity<List<Application>> getByJobId(@PathVariable("jobId") Long jobId, HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff() && !caller.isInterviewer()) {
            throw new ForbiddenException("Access denied: insufficient permissions to list job applications");
        }
        return ResponseEntity.ok(applicationService.getApplicationsByJobId(jobId));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Application> updateApplication(
            @PathVariable("id") Long id,
            @RequestBody Application application,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only staff roles can edit applications");
        }
        return ResponseEntity.ok(applicationService.updateApplication(id, application));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<Application> updateStatus(
            @PathVariable("id") Long id,
            @RequestBody Map<String, String> body,
            @RequestHeader(value = "X-Skip-Pipeline-Sync", required = false) String skipSync,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only staff roles can update application status");
        }
        String status = body != null ? body.get("status") : null;
        if (!caller.internalService() && "RECRUITER".equals(caller.normalizedRole())
                && status != null && ("OFFER".equalsIgnoreCase(status.trim()) || "HIRED".equalsIgnoreCase(status.trim()))) {
            throw new ForbiddenException("Final Offer and Hire approvals require HR Manager or Admin role");
        }
        String rejectionReason = body != null ? body.get("rejectionReason") : null;
        String notes = body != null ? body.get("notes") : null;
        boolean syncPipeline = !"true".equalsIgnoreCase(skipSync);
        return ResponseEntity.ok(applicationService.updateStatus(id, status, rejectionReason, notes, syncPipeline));
    }

    @PostMapping("/{id}/sync-status")
    public ResponseEntity<Application> syncStatusFromPipeline(
            @PathVariable("id") Long id,
            @RequestBody Map<String, String> body,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Insufficient permissions to sync application status");
        }
        String status = body != null ? body.get("status") : null;
        String rejectionReason = body != null ? body.get("rejectionReason") : null;
        String notes = body != null ? body.get("notes") : null;
        boolean syncPipeline = body != null && "true".equalsIgnoreCase(body.get("syncPipeline"));
        return ResponseEntity.ok(applicationService.updateStatus(id, status, rejectionReason, notes, syncPipeline));
    }

    @PatchMapping("/{id}/assign")
    public ResponseEntity<Application> assignRecruiter(
            @PathVariable("id") Long id,
            @RequestBody Map<String, Object> body,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only staff roles can assign recruiters");
        }
        if (body == null || body.get("recruiterId") == null) {
            throw new BadRequestException("recruiterId is required");
        }
        Long recruiterId = Long.valueOf(body.get("recruiterId").toString());
        String recruiterName = body.get("recruiterName") != null ? body.get("recruiterName").toString() : "Lead Recruiter";
        return ResponseEntity.ok(applicationService.assignRecruiter(id, recruiterId, recruiterName));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteApplication(@PathVariable("id") Long id, HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only staff roles can delete applications");
        }
        applicationService.deleteApplication(id);
        return ResponseEntity.noContent().build();
    }
}
