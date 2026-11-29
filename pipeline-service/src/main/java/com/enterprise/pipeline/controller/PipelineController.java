package com.enterprise.pipeline.controller;

import com.enterprise.pipeline.dto.MoveStageRequest;
import com.enterprise.pipeline.entity.CandidatePipeline;
import com.enterprise.pipeline.entity.PipelineHistory;
import com.enterprise.pipeline.entity.PipelineStage;
import com.enterprise.pipeline.exception.ForbiddenException;
import com.enterprise.pipeline.security.CallerAuthService;
import com.enterprise.pipeline.security.CallerContext;
import com.enterprise.pipeline.service.PipelineService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/pipeline")
public class PipelineController {

    @Autowired
    private PipelineService pipelineService;

    @Autowired
    private CallerAuthService callerAuthService;

    @PostMapping
    public ResponseEntity<CandidatePipeline> createPipelineEntry(
            @Valid @RequestBody CandidatePipeline pipeline,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only staff roles can initialize pipeline records");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(pipelineService.createPipelineEntry(pipeline));
    }

    @GetMapping
    public ResponseEntity<List<CandidatePipeline>> getAllPipelines(
            @RequestParam(name = "jobId", required = false) Long jobId,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff() && !caller.isInterviewer()) {
            throw new ForbiddenException("Access denied: candidates cannot view recruitment pipelines");
        }
        return ResponseEntity.ok(pipelineService.getAllPipelines(jobId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CandidatePipeline> getPipelineById(@PathVariable("id") Long id, HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff() && !caller.isInterviewer()) {
            throw new ForbiddenException("Access denied: candidates cannot view recruitment pipelines");
        }
        return ResponseEntity.ok(pipelineService.getPipelineById(id));
    }

    @GetMapping("/application/{applicationId}")
    public ResponseEntity<CandidatePipeline> getPipelineByApplicationId(
            @PathVariable("applicationId") Long applicationId,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff() && !caller.isInterviewer()) {
            throw new ForbiddenException("Access denied: candidates cannot view recruitment pipelines");
        }
        return ResponseEntity.ok(pipelineService.getPipelineByApplicationId(applicationId));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CandidatePipeline> updatePipeline(
            @PathVariable("id") Long id,
            @RequestBody CandidatePipeline pipeline,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only staff roles can update pipeline records");
        }
        return ResponseEntity.ok(pipelineService.updatePipeline(id, pipeline));
    }

    @PostMapping("/{id}/move")
    public ResponseEntity<CandidatePipeline> moveStage(
            @PathVariable("id") Long id,
            @Valid @RequestBody MoveStageRequest moveRequest,
            @RequestHeader(value = "X-Skip-Application-Sync", required = false) String skipAppSync,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only staff roles can move candidate pipeline stages");
        }
        if (!caller.internalService() && "RECRUITER".equals(caller.normalizedRole())
                && (moveRequest.getToStage() == PipelineStage.OFFER || moveRequest.getToStage() == PipelineStage.HIRED)) {
            throw new ForbiddenException("Offer and Hire stage approvals require HR Manager or Admin role");
        }
        boolean syncApplication = !"true".equalsIgnoreCase(skipAppSync);
        return ResponseEntity.ok(pipelineService.moveStage(id, moveRequest, syncApplication));
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<List<PipelineHistory>> getPipelineHistory(@PathVariable("id") Long id, HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff() && !caller.isInterviewer()) {
            throw new ForbiddenException("Access denied: candidates cannot view pipeline history");
        }
        return ResponseEntity.ok(pipelineService.getPipelineHistory(id));
    }

    @GetMapping("/history/all")
    public ResponseEntity<List<PipelineHistory>> getAllHistory(HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only staff roles can inspect global pipeline audit logs");
        }
        return ResponseEntity.ok(pipelineService.getAllHistory());
    }

    @GetMapping("/kanban")
    public ResponseEntity<Map<String, List<CandidatePipeline>>> getKanbanBoard(
            @RequestParam(name = "jobId", required = false) Long jobId,
            HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff() && !caller.isInterviewer()) {
            throw new ForbiddenException("Access denied: candidates cannot view Kanban board");
        }
        return ResponseEntity.ok(pipelineService.getKanbanBoard(jobId));
    }

    @GetMapping("/analytics")
    public ResponseEntity<Map<String, Object>> getAnalytics(HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only staff roles can view recruitment analytics");
        }
        return ResponseEntity.ok(pipelineService.getAnalytics());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deletePipeline(@PathVariable("id") Long id, HttpServletRequest request) {
        CallerContext caller = callerAuthService.requireCaller(request);
        if (!caller.internalService() && !caller.isStaff()) {
            throw new ForbiddenException("Only staff roles can delete pipeline records");
        }
        pipelineService.deletePipeline(id);
        return ResponseEntity.noContent().build();
    }
}
