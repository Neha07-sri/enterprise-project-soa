package com.enterprise.candidate.controller;

import com.enterprise.candidate.entity.Candidate;
import com.enterprise.candidate.exception.ForbiddenException;
import com.enterprise.candidate.security.CallerAuthService;
import com.enterprise.candidate.security.CallerContext;
import com.enterprise.candidate.service.CandidateService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/candidates")
public class CandidateController {

    @Autowired
    private CandidateService candidateService;

    @Autowired
    private CallerAuthService callerAuthService;

    @PostMapping
    public ResponseEntity<Candidate> createCandidate(@Valid @RequestBody Candidate candidate, HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            if (!caller.isCandidate()) {
                throw new ForbiddenException("Insufficient permissions to create candidate profiles");
            }
            if (candidate.getEmail() == null || !candidate.getEmail().trim().equalsIgnoreCase(caller.email())) {
                throw new ForbiddenException("Candidates can only create a profile for their own email");
            }
            candidate.setStatus("NEW");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(candidateService.createCandidate(candidate));
    }

    @GetMapping
    public ResponseEntity<List<Candidate>> getAllCandidates(
            @RequestParam(name = "query", required = false) String query,
            @RequestParam(name = "skills", required = false) String skills,
            @RequestParam(name = "status", required = false) String status,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff() && !caller.isInterviewer()) {
            throw new ForbiddenException("Access denied: cannot list all candidate profiles");
        }
        return ResponseEntity.ok(candidateService.getAllCandidates(query, skills, status));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Candidate> getCandidateById(@PathVariable("id") Long id, HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        Candidate found = candidateService.getCandidateById(id);
        if (!caller.internalService() && caller.isCandidate()) {
            if (found.getEmail() == null || !found.getEmail().trim().equalsIgnoreCase(caller.email())) {
                throw new ForbiddenException("Access denied: you can only view your own candidate profile");
            }
        }
        return ResponseEntity.ok(found);
    }

    @GetMapping("/email/{email}")
    public ResponseEntity<Candidate> getCandidateByEmail(@PathVariable("email") String email, HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && caller.isCandidate()) {
            if (email == null || !email.trim().equalsIgnoreCase(caller.email())) {
                throw new ForbiddenException("Access denied: you can only view your own candidate profile");
            }
        }
        return ResponseEntity.ok(candidateService.getCandidateByEmail(email));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Candidate> updateCandidate(
            @PathVariable("id") Long id,
            @Valid @RequestBody Candidate candidate,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            if (!caller.isCandidate()) {
                throw new ForbiddenException("Insufficient permissions to update candidate profile");
            }
            Candidate existing = candidateService.getCandidateById(id);
            if (existing.getEmail() == null || !existing.getEmail().trim().equalsIgnoreCase(caller.email())) {
                throw new ForbiddenException("Access denied: you can only update your own candidate profile");
            }
            candidate.setEmail(existing.getEmail());
            candidate.setStatus(existing.getStatus());
        }
        return ResponseEntity.ok(candidateService.updateCandidate(id, candidate));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<Candidate> updateCandidateStatus(
            @PathVariable("id") Long id,
            @RequestBody Map<String, String> body,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only staff roles can update candidate recruitment status");
        }
        String status = body != null ? body.get("status") : null;
        return ResponseEntity.ok(candidateService.updateCandidateStatus(id, status));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteCandidate(@PathVariable("id") Long id, HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only staff roles can delete candidate profiles");
        }
        candidateService.deleteCandidate(id);
        return ResponseEntity.noContent().build();
    }
}
