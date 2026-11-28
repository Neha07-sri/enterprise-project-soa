package com.enterprise.application.controller;

import com.enterprise.application.entity.Application;
import com.enterprise.application.exception.BadRequestException;
import com.enterprise.application.service.ApplicationService;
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

    @PostMapping
    public ResponseEntity<Application> createApplication(@Valid @RequestBody Application application) {
        return ResponseEntity.status(HttpStatus.CREATED).body(applicationService.createApplication(application));
    }

    @GetMapping
    public ResponseEntity<List<Application>> getAllApplications(@RequestParam(name = "status", required = false) String status) {
        return ResponseEntity.ok(applicationService.getAllApplications(status));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Application> getApplicationById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(applicationService.getApplicationById(id));
    }

    @GetMapping("/candidate/{candidateId}")
    public ResponseEntity<List<Application>> getByCandidateId(@PathVariable("candidateId") Long candidateId) {
        return ResponseEntity.ok(applicationService.getApplicationsByCandidateId(candidateId));
    }

    @GetMapping("/job/{jobId}")
    public ResponseEntity<List<Application>> getByJobId(@PathVariable("jobId") Long jobId) {
        return ResponseEntity.ok(applicationService.getApplicationsByJobId(jobId));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Application> updateApplication(@PathVariable("id") Long id, @RequestBody Application application) {
        return ResponseEntity.ok(applicationService.updateApplication(id, application));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<Application> updateStatus(@PathVariable("id") Long id, @RequestBody Map<String, String> body) {
        String status = body != null ? body.get("status") : null;
        return ResponseEntity.ok(applicationService.updateStatus(id, status));
    }

    @PatchMapping("/{id}/assign")
    public ResponseEntity<Application> assignRecruiter(@PathVariable("id") Long id, @RequestBody Map<String, Object> body) {
        if (body == null || body.get("recruiterId") == null) {
            throw new BadRequestException("recruiterId is required");
        }
        Long recruiterId = Long.valueOf(body.get("recruiterId").toString());
        String recruiterName = body.get("recruiterName") != null ? body.get("recruiterName").toString() : "Lead Recruiter";
        return ResponseEntity.ok(applicationService.assignRecruiter(id, recruiterId, recruiterName));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteApplication(@PathVariable("id") Long id) {
        applicationService.deleteApplication(id);
        return ResponseEntity.noContent().build();
    }
}
